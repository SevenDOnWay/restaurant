-- =====================================================================
-- Restaurant Management System — database schema (public schema only)
-- File   : database/schema.sql
-- Target : PostgreSQL 15+ (generated with pg_dump 18 from Neon)
--
-- Load into an empty database, then load seed-data.sql:
--   psql "$DATABASE_URL" -v ON_ERROR_STOP=1 -f database/schema.sql
--   psql "$DATABASE_URL" -v ON_ERROR_STOP=1 -f database/seed-data.sql
--
-- Regenerate:
--   pg_dump "$DATABASE_URL" --schema-only --schema=public --no-owner --no-privileges
-- =====================================================================

SET statement_timeout = 0;
SET lock_timeout = 0;
SET idle_in_transaction_session_timeout = 0;
SET client_encoding = 'UTF8';
SET standard_conforming_strings = on;
SELECT pg_catalog.set_config('search_path', '', false);
SET check_function_bodies = false;
SET xmloption = content;
SET client_min_messages = warning;
SET row_security = off;

--
-- Name: fn_abandon_stale_carts(integer); Type: FUNCTION; Schema: public; Owner: -
--

CREATE FUNCTION public.fn_abandon_stale_carts(p_days integer DEFAULT 7) RETURNS integer
    LANGUAGE plpgsql
    AS $$
DECLARE
    v_count INTEGER;
BEGIN
    UPDATE carts SET status = 'ABANDONED'
     WHERE status = 'ACTIVE' AND updated_at < now() - make_interval(days => p_days);
    GET DIAGNOSTICS v_count = ROW_COUNT;
    RETURN v_count;
END;
$$;

--
-- Name: FUNCTION fn_abandon_stale_carts(p_days integer); Type: COMMENT; Schema: public; Owner: -
--

COMMENT ON FUNCTION public.fn_abandon_stale_carts(p_days integer) IS 'Marks ACTIVE carts without activity for N days as ABANDONED. Returns the number of carts.';

--
-- Name: fn_cart_items_before_write(); Type: FUNCTION; Schema: public; Owner: -
--

CREATE FUNCTION public.fn_cart_items_before_write() RETURNS trigger
    LANGUAGE plpgsql
    AS $$
DECLARE
    v_cart_status  VARCHAR(12);
    v_name         VARCHAR(120);
    v_is_active    BOOLEAN;
    v_available    BOOLEAN;
    v_hours        SMALLINT;
BEGIN
    SELECT status INTO v_cart_status FROM carts WHERE id = coalesce(NEW.cart_id, OLD.cart_id);
    IF v_cart_status IS DISTINCT FROM 'ACTIVE' THEN
        IF TG_OP = 'DELETE' AND v_cart_status IS NULL THEN
            RETURN OLD;                                   -- the cart itself is being deleted
        END IF;
        RAISE EXCEPTION 'Cart % is % — its items can no longer be changed',
                        coalesce(NEW.cart_id, OLD.cart_id), v_cart_status USING ERRCODE = 'check_violation';
    END IF;

    IF TG_OP = 'DELETE' THEN
        RETURN OLD;                                       -- removing a dish is always allowed
    END IF;

    SELECT name, is_active, is_available, advance_order_hours
      INTO v_name, v_is_active, v_available, v_hours
      FROM menu_items WHERE id = NEW.menu_item_id;

    IF NOT v_is_active THEN
        RAISE EXCEPTION '"%" is no longer on the menu', v_name USING ERRCODE = 'check_violation';
    ELSIF NOT v_available AND (TG_OP = 'INSERT' OR NEW.quantity > OLD.quantity) THEN
        RAISE EXCEPTION '"%" is sold out right now', v_name USING ERRCODE = 'check_violation';
    ELSIF v_hours > 0 THEN
        RAISE EXCEPTION '"%" needs % hours notice and can only be pre-ordered with a table booking',
                        v_name, v_hours USING ERRCODE = 'check_violation';
    END IF;
    RETURN NEW;
END;
$$;

--
-- Name: fn_cart_items_touch_cart(); Type: FUNCTION; Schema: public; Owner: -
--

CREATE FUNCTION public.fn_cart_items_touch_cart() RETURNS trigger
    LANGUAGE plpgsql
    AS $$
BEGIN
    UPDATE carts SET updated_at = now()               -- fn_set_updated_at also sets it
     WHERE id = coalesce(NEW.cart_id, OLD.cart_id) AND status = 'ACTIVE';
    RETURN NULL;
END;
$$;

--
-- Name: fn_carts_before_write(); Type: FUNCTION; Schema: public; Owner: -
--

CREATE FUNCTION public.fn_carts_before_write() RETURNS trigger
    LANGUAGE plpgsql
    AS $$
DECLARE
    v_is_staff  BOOLEAN;
    v_active    BOOLEAN;
BEGIN
    IF TG_OP = 'UPDATE' AND OLD.status <> 'ACTIVE' THEN
        RAISE EXCEPTION 'Cart % is % and can no longer be changed', OLD.id, OLD.status
              USING ERRCODE = 'check_violation';
    END IF;

    IF TG_OP = 'INSERT' OR NEW.customer_id <> OLD.customer_id THEN
        SELECT r.is_staff, u.is_active INTO v_is_staff, v_active
          FROM users u JOIN roles r ON r.id = u.role_id
         WHERE u.id = NEW.customer_id;

        IF v_is_staff IS DISTINCT FROM FALSE THEN
            RAISE EXCEPTION 'User % is not a customer and cannot own a cart', NEW.customer_id
                  USING ERRCODE = 'check_violation';
        ELSIF NOT v_active THEN
            RAISE EXCEPTION 'User % is deactivated', NEW.customer_id USING ERRCODE = 'check_violation';
        END IF;
    END IF;
    RETURN NEW;
END;
$$;

--
-- Name: fn_checkout_cart(bigint, character varying, character varying, character varying); Type: FUNCTION; Schema: public; Owner: -
--

CREATE FUNCTION public.fn_checkout_cart(p_cart_id bigint, p_recipient_name character varying DEFAULT NULL::character varying, p_recipient_phone character varying DEFAULT NULL::character varying, p_delivery_address character varying DEFAULT NULL::character varying) RETURNS bigint
    LANGUAGE plpgsql
    AS $$
    DECLARE
        v_cart       carts%ROWTYPE;
        v_items      INTEGER;
        v_blocked    TEXT;
        v_prefix     TEXT;
        v_seq        INTEGER;
        v_order_id   BIGINT;
        v_name       VARCHAR(100);
        v_phone      VARCHAR(15);
        v_address    VARCHAR(255);
    BEGIN
        SELECT * INTO v_cart FROM carts WHERE id = p_cart_id FOR UPDATE;
        IF NOT FOUND THEN
            RAISE EXCEPTION 'Cart % does not exist', p_cart_id USING ERRCODE = 'no_data_found';
        ELSIF v_cart.status <> 'ACTIVE' THEN
            RAISE EXCEPTION 'Cart % is already %', p_cart_id, v_cart.status USING ERRCODE = 'check_violation';
        END IF;

        SELECT count(*) INTO v_items FROM cart_items WHERE cart_id = p_cart_id;
        IF v_items = 0 THEN
            RAISE EXCEPTION 'Cart % is empty', p_cart_id USING ERRCODE = 'check_violation';
        END IF;

        SELECT string_agg('"' || m.name || '"', ', ' ORDER BY m.name) INTO v_blocked
          FROM cart_items ci JOIN menu_items m ON m.id = ci.menu_item_id
         WHERE ci.cart_id = p_cart_id AND NOT (m.is_active AND m.is_available);
        IF v_blocked IS NOT NULL THEN
            RAISE EXCEPTION 'Not available any more: % — remove them from the cart first', v_blocked
                  USING ERRCODE = 'check_violation';
        END IF;

        IF v_cart.order_type = 'DELIVERY' THEN
            SELECT coalesce(p_recipient_name, u.full_name),
                   coalesce(p_recipient_phone, u.phone),
                   coalesce(p_delivery_address, cp.default_address)
              INTO v_name, v_phone, v_address
              FROM users u LEFT JOIN customer_profiles cp ON cp.user_id = u.id
             WHERE u.id = v_cart.customer_id;

            IF v_address IS NULL OR v_phone IS NULL THEN
                RAISE EXCEPTION 'A delivery address and phone number are required for delivery'
                      USING ERRCODE = 'not_null_violation';
            END IF;
        END IF;

        v_prefix := 'ORD-' || to_char(now() AT TIME ZONE 'Asia/Ho_Chi_Minh', 'YYYYMMDD') || '-';
        PERFORM pg_advisory_xact_lock(hashtext(v_prefix));
        SELECT coalesce(max(substr(order_code, 14)::INTEGER), 0) + 1 INTO v_seq
          FROM orders WHERE order_code LIKE v_prefix || '%';

        INSERT INTO orders (order_code, order_type, status, customer_id, note, ordered_at, created_by, updated_by)
        VALUES (v_prefix || lpad(v_seq::TEXT, 4, '0'), v_cart.order_type, 'PENDING', v_cart.customer_id,
                v_cart.note, now(), v_cart.customer_id, v_cart.customer_id)
        RETURNING id INTO v_order_id;

        IF v_cart.order_type = 'DELIVERY' THEN
            INSERT INTO order_deliveries (order_id, recipient_name, recipient_phone, delivery_address, created_by, updated_by)
            VALUES (v_order_id, v_name, v_phone, v_address, v_cart.customer_id, v_cart.customer_id);
        END IF;

        INSERT INTO order_items (order_id, menu_item_id, quantity, note, created_by, updated_by)
        SELECT v_order_id, ci.menu_item_id, ci.quantity, ci.note, v_cart.customer_id, v_cart.customer_id
          FROM cart_items ci
         WHERE ci.cart_id = p_cart_id
         ORDER BY ci.added_at;

        UPDATE carts
           SET status = 'CHECKED_OUT', order_id = v_order_id, checked_out_at = greatest(clock_timestamp(), created_at), updated_by = v_cart.customer_id
         WHERE id = p_cart_id;

        RETURN v_order_id;
    END;
    $$;

--
-- Name: FUNCTION fn_checkout_cart(p_cart_id bigint, p_recipient_name character varying, p_recipient_phone character varying, p_delivery_address character varying); Type: COMMENT; Schema: public; Owner: -
--

COMMENT ON FUNCTION public.fn_checkout_cart(p_cart_id bigint, p_recipient_name character varying, p_recipient_phone character varying, p_delivery_address character varying) IS 'Turns an ACTIVE cart into a PENDING order (+ delivery details) in one transaction. Returns orders.id.';

--
-- Name: fn_ingredients_check_recipe_units(); Type: FUNCTION; Schema: public; Owner: -
--

CREATE FUNCTION public.fn_ingredients_check_recipe_units() RETURNS trigger
    LANGUAGE plpgsql
    AS $$
DECLARE
    v_bad TEXT;
BEGIN
    IF NEW.unit IS NOT DISTINCT FROM OLD.unit THEN
        RETURN NEW;
    END IF;
    SELECT string_agg('"' || m.name || '" (' || mii.quantity_required || ' ' || mii.unit || ')', ', ' ORDER BY m.name)
      INTO v_bad
      FROM menu_item_ingredients mii JOIN menu_items m ON m.id = mii.menu_item_id
     WHERE mii.ingredient_id = NEW.id
       AND (fn_unit_factor(mii.unit, NEW.unit) IS NULL
            OR mii.quantity_required * fn_unit_factor(mii.unit, NEW.unit) < 0.001);
    IF v_bad IS NOT NULL THEN
        RAISE EXCEPTION 'Cannot change % to unit "%": recipes use it as %', NEW.name, NEW.unit, v_bad
              USING ERRCODE = 'check_violation';
    END IF;
    RETURN NEW;
END;
$$;

--
-- Name: fn_menu_item_ingredients_check_unit(); Type: FUNCTION; Schema: public; Owner: -
--

CREATE FUNCTION public.fn_menu_item_ingredients_check_unit() RETURNS trigger
    LANGUAGE plpgsql
    AS $$
DECLARE
    v_name   TEXT;
    v_unit   TEXT;
    v_factor NUMERIC;
BEGIN
    SELECT name, unit INTO v_name, v_unit FROM ingredients WHERE id = NEW.ingredient_id;
    IF NOT FOUND THEN
        RETURN NEW;  -- fk_mii_ingredient reports the missing ingredient
    END IF;
    v_factor := fn_unit_factor(NEW.unit, v_unit);
    IF v_factor IS NULL THEN
        RAISE EXCEPTION 'Recipe unit "%" cannot be converted to "%" (stock unit of %)', NEW.unit, v_unit, v_name
              USING ERRCODE = 'check_violation';
    END IF;
    IF NEW.quantity_required * v_factor < 0.001 THEN
        RAISE EXCEPTION '% % of % is below 0.001 %, the smallest stock amount; store it in a smaller unit',
              NEW.quantity_required, NEW.unit, v_name, v_unit
              USING ERRCODE = 'check_violation';
    END IF;
    RETURN NEW;
END;
$$;

--
-- Name: fn_order_deliveries_check_type(); Type: FUNCTION; Schema: public; Owner: -
--

CREATE FUNCTION public.fn_order_deliveries_check_type() RETURNS trigger
    LANGUAGE plpgsql
    AS $$
BEGIN
    IF (SELECT order_type FROM orders WHERE id = NEW.order_id) <> 'DELIVERY' THEN
        RAISE EXCEPTION 'Order % is not a DELIVERY order', NEW.order_id USING ERRCODE = 'check_violation';
    END IF;
    RETURN NEW;
END;
$$;

--
-- Name: fn_order_items_before_write(); Type: FUNCTION; Schema: public; Owner: -
--

CREATE FUNCTION public.fn_order_items_before_write() RETURNS trigger
    LANGUAGE plpgsql
    AS $$
DECLARE
    v_price NUMERIC(12,2);
    v_name  VARCHAR(120);
BEGIN
    IF TG_OP = 'INSERT' AND (NEW.unit_price IS NULL OR NEW.menu_item_name_snapshot IS NULL) THEN
        SELECT price, name INTO v_price, v_name FROM menu_items WHERE id = NEW.menu_item_id;
        NEW.unit_price              := coalesce(NEW.unit_price, v_price);
        NEW.menu_item_name_snapshot := coalesce(NEW.menu_item_name_snapshot, v_name);
    END IF;
    NEW.line_total := NEW.quantity * NEW.unit_price;
    RETURN NEW;
END;
$$;

--
-- Name: fn_order_items_default_price(); Type: FUNCTION; Schema: public; Owner: -
--

CREATE FUNCTION public.fn_order_items_default_price() RETURNS trigger
    LANGUAGE plpgsql
    AS $$
BEGIN
    IF NEW.unit_price IS NULL THEN
        SELECT price INTO NEW.unit_price FROM menu_items WHERE id = NEW.menu_item_id;
    END IF;
    RETURN NEW;
END;
$$;

--
-- Name: fn_order_items_recalc_order(); Type: FUNCTION; Schema: public; Owner: -
--

CREATE FUNCTION public.fn_order_items_recalc_order() RETURNS trigger
    LANGUAGE plpgsql
    AS $$
DECLARE
    v_order_ids BIGINT[];
BEGIN
    IF TG_OP = 'DELETE' THEN
        v_order_ids := ARRAY[OLD.order_id];
    ELSIF TG_OP = 'UPDATE' THEN
        v_order_ids := ARRAY[OLD.order_id, NEW.order_id];
    ELSE
        v_order_ids := ARRAY[NEW.order_id];
    END IF;

    UPDATE orders o
       SET subtotal = coalesce((SELECT sum(oi.line_total)
                                  FROM order_items oi
                                 WHERE oi.order_id = o.id
                                   AND oi.kitchen_status <> 'CANCELLED'), 0)
     WHERE o.id = ANY (v_order_ids);
    RETURN NULL;
END;
$$;

--
-- Name: fn_order_items_refresh_order(); Type: FUNCTION; Schema: public; Owner: -
--

CREATE FUNCTION public.fn_order_items_refresh_order() RETURNS trigger
    LANGUAGE plpgsql
    AS $$
BEGIN
    IF TG_OP IN ('UPDATE', 'DELETE') THEN PERFORM fn_refresh_order(OLD.order_id); END IF;
    IF TG_OP IN ('INSERT', 'UPDATE') AND (TG_OP = 'INSERT' OR NEW.order_id <> OLD.order_id) THEN
        PERFORM fn_refresh_order(NEW.order_id);
    END IF;
    RETURN NULL;
END;
$$;

--
-- Name: fn_orders_compute_totals(); Type: FUNCTION; Schema: public; Owner: -
--

CREATE FUNCTION public.fn_orders_compute_totals() RETURNS trigger
    LANGUAGE plpgsql
    AS $$
BEGIN
    NEW.tax_amount   := round(NEW.subtotal * NEW.tax_rate, 2);
    NEW.total_amount := greatest(NEW.subtotal + NEW.tax_amount - NEW.discount_amount, 0);
    RETURN NEW;
END;
$$;

--
-- Name: fn_orders_delivery_required(); Type: FUNCTION; Schema: public; Owner: -
--

CREATE FUNCTION public.fn_orders_delivery_required() RETURNS trigger
    LANGUAGE plpgsql
    AS $$
BEGIN
    IF NEW.order_type = 'DELIVERY'
       AND NOT EXISTS (SELECT 1 FROM order_deliveries WHERE order_id = NEW.id) THEN
        RAISE EXCEPTION 'DELIVERY order % has no delivery details', NEW.order_code
              USING ERRCODE = 'check_violation';
    END IF;
    RETURN NULL;
END;
$$;

--
-- Name: fn_payments_refresh_order(); Type: FUNCTION; Schema: public; Owner: -
--

CREATE FUNCTION public.fn_payments_refresh_order() RETURNS trigger
    LANGUAGE plpgsql
    AS $$
BEGIN
    IF TG_OP IN ('UPDATE', 'DELETE') THEN PERFORM fn_refresh_order(OLD.order_id); END IF;
    IF TG_OP IN ('INSERT', 'UPDATE') AND (TG_OP = 'INSERT' OR NEW.order_id <> OLD.order_id) THEN
        PERFORM fn_refresh_order(NEW.order_id);
    END IF;
    RETURN NULL;
END;
$$;

--
-- Name: fn_profiles_check_role(); Type: FUNCTION; Schema: public; Owner: -
--

CREATE FUNCTION public.fn_profiles_check_role() RETURNS trigger
    LANGUAGE plpgsql
    AS $$
DECLARE
    v_is_staff BOOLEAN;
BEGIN
    SELECT r.is_staff INTO v_is_staff
      FROM users u JOIN roles r ON r.id = u.role_id
     WHERE u.id = NEW.user_id;

    IF TG_TABLE_NAME = 'staff_profiles' AND v_is_staff IS NOT TRUE THEN
        RAISE EXCEPTION 'User % does not have a staff role, cannot create a staff profile', NEW.user_id
              USING ERRCODE = 'check_violation';
    ELSIF TG_TABLE_NAME = 'customer_profiles' AND v_is_staff IS NOT FALSE THEN
        RAISE EXCEPTION 'User % is not a customer, cannot create a customer profile', NEW.user_id
              USING ERRCODE = 'check_violation';
    END IF;
    RETURN NEW;
END;
$$;

--
-- Name: fn_refresh_order(bigint); Type: FUNCTION; Schema: public; Owner: -
--

CREATE FUNCTION public.fn_refresh_order(p_order_id bigint) RETURNS void
    LANGUAGE plpgsql
    AS $$
DECLARE
    v_paid     NUMERIC(12,2);
    v_refunded BOOLEAN;
    v_total    NUMERIC(12,2);
BEGIN
    -- subtotal = Σ line_total of non-cancelled lines (tax & total are generated columns)
    UPDATE orders o
       SET subtotal = coalesce((SELECT sum(oi.line_total) FROM order_items oi
                                 WHERE oi.order_id = o.id AND oi.kitchen_status <> 'CANCELLED'), 0)
     WHERE o.id = p_order_id;

    -- payment_status from successful / refunded payments
    SELECT coalesce(sum(amount) FILTER (WHERE status = 'SUCCESS'), 0),
           bool_or(status = 'REFUNDED')
      INTO v_paid, v_refunded
      FROM payments WHERE order_id = p_order_id;
    SELECT total_amount INTO v_total FROM orders WHERE id = p_order_id;

    UPDATE orders
       SET payment_status = CASE
               WHEN v_paid = 0 AND coalesce(v_refunded, FALSE) THEN 'REFUNDED'
               WHEN v_paid = 0                                 THEN 'UNPAID'
               WHEN v_paid < v_total                           THEN 'PARTIALLY_PAID'
               ELSE 'PAID' END
     WHERE id = p_order_id;
END;
$$;

--
-- Name: fn_reservation_tables_no_overlap(); Type: FUNCTION; Schema: public; Owner: -
--

CREATE FUNCTION public.fn_reservation_tables_no_overlap() RETURNS trigger
    LANGUAGE plpgsql
    AS $$
DECLARE
    v_conflict VARCHAR(20);
BEGIN
    SELECT r2.reservation_code INTO v_conflict
      FROM reservations r1
      JOIN reservation_tables rt2 ON rt2.table_id = NEW.table_id AND rt2.reservation_id <> NEW.reservation_id
      JOIN reservations r2        ON r2.id = rt2.reservation_id
     WHERE r1.id = NEW.reservation_id
       AND r1.status NOT IN ('CANCELLED', 'NO_SHOW', 'COMPLETED')
       AND r2.status NOT IN ('CANCELLED', 'NO_SHOW', 'COMPLETED')
       AND tstzrange(r1.start_time, r1.end_time) && tstzrange(r2.start_time, r2.end_time)
     LIMIT 1;

    IF v_conflict IS NOT NULL THEN
        RAISE EXCEPTION 'Table % is already booked by reservation % for an overlapping time',
                        NEW.table_id, v_conflict USING ERRCODE = 'exclusion_violation';
    END IF;
    RETURN NEW;
END;
$$;

--
-- Name: fn_reservations_no_overlap(); Type: FUNCTION; Schema: public; Owner: -
--

CREATE FUNCTION public.fn_reservations_no_overlap() RETURNS trigger
    LANGUAGE plpgsql
    AS $$
DECLARE
    v_conflict VARCHAR(20);
BEGIN
    IF NEW.status IN ('CANCELLED', 'NO_SHOW', 'COMPLETED') THEN
        RETURN NEW;
    END IF;

    SELECT r2.reservation_code INTO v_conflict
      FROM reservation_tables rt1
      JOIN reservation_tables rt2 ON rt2.table_id = rt1.table_id AND rt2.reservation_id <> NEW.id
      JOIN reservations r2        ON r2.id = rt2.reservation_id
     WHERE rt1.reservation_id = NEW.id
       AND r2.status NOT IN ('CANCELLED', 'NO_SHOW', 'COMPLETED')
       AND tstzrange(NEW.start_time, NEW.end_time) && tstzrange(r2.start_time, r2.end_time)
     LIMIT 1;

    IF v_conflict IS NOT NULL THEN
        RAISE EXCEPTION 'Reservation % overlaps reservation % on the same table',
                        NEW.reservation_code, v_conflict USING ERRCODE = 'exclusion_violation';
    END IF;
    RETURN NEW;
END;
$$;

--
-- Name: fn_reviews_check_order(); Type: FUNCTION; Schema: public; Owner: -
--

CREATE FUNCTION public.fn_reviews_check_order() RETURNS trigger
    LANGUAGE plpgsql
    AS $$
DECLARE
    v_status   VARCHAR(10);
    v_customer BIGINT;
    v_kitchen  VARCHAR(10);
BEGIN
    SELECT o.status, o.customer_id, oi.kitchen_status
      INTO v_status, v_customer, v_kitchen
      FROM order_items oi JOIN orders o ON o.id = oi.order_id
     WHERE oi.id = NEW.order_item_id;

    IF v_customer IS NULL THEN
        RAISE EXCEPTION 'Walk-in orders (no customer account) cannot be reviewed' USING ERRCODE = 'check_violation';
    ELSIF v_status <> 'COMPLETED' THEN
        RAISE EXCEPTION 'Only completed orders can be reviewed (order status is %)', v_status USING ERRCODE = 'check_violation';
    ELSIF v_kitchen = 'CANCELLED' THEN
        RAISE EXCEPTION 'A cancelled order line cannot be reviewed' USING ERRCODE = 'check_violation';
    END IF;
    RETURN NEW;
END;
$$;

--
-- Name: fn_reviews_refresh_rating(); Type: FUNCTION; Schema: public; Owner: -
--

CREATE FUNCTION public.fn_reviews_refresh_rating() RETURNS trigger
    LANGUAGE plpgsql
    AS $$
DECLARE
    v_item_ids BIGINT[];
BEGIN
    IF TG_OP = 'DELETE' THEN
        v_item_ids := ARRAY[OLD.menu_item_id];
    ELSIF TG_OP = 'UPDATE' THEN
        v_item_ids := ARRAY[OLD.menu_item_id, NEW.menu_item_id];
    ELSE
        v_item_ids := ARRAY[NEW.menu_item_id];
    END IF;

    UPDATE menu_items m
       SET average_rating = coalesce((SELECT round(avg(r.rating), 2) FROM reviews r
                                       WHERE r.menu_item_id = m.id AND r.is_visible), 0),
           review_count   = (SELECT count(*) FROM reviews r
                              WHERE r.menu_item_id = m.id AND r.is_visible)
     WHERE m.id = ANY (v_item_ids);
    RETURN NULL;
END;
$$;

--
-- Name: fn_set_updated_at(); Type: FUNCTION; Schema: public; Owner: -
--

CREATE FUNCTION public.fn_set_updated_at() RETURNS trigger
    LANGUAGE plpgsql
    AS $$
BEGIN
    NEW.updated_at := now();
    RETURN NEW;
END;
$$;

--
-- Name: fn_unit_factor(character varying, character varying); Type: FUNCTION; Schema: public; Owner: -
--

CREATE FUNCTION public.fn_unit_factor(p_from character varying, p_to character varying) RETURNS numeric
    LANGUAGE sql IMMUTABLE
    AS $$
    SELECT CASE
        WHEN p_from = p_to                  THEN 1::numeric
        WHEN p_from = 'g'  AND p_to = 'kg'  THEN 0.001::numeric
        WHEN p_from = 'kg' AND p_to = 'g'   THEN 1000::numeric
        WHEN p_from = 'ml' AND p_to = 'l'   THEN 0.001::numeric
        WHEN p_from = 'l'  AND p_to = 'ml'  THEN 1000::numeric
    END
    $$;

--
-- Name: FUNCTION fn_unit_factor(p_from character varying, p_to character varying); Type: COMMENT; Schema: public; Owner: -
--

COMMENT ON FUNCTION public.fn_unit_factor(p_from character varying, p_to character varying) IS 'Multiply a recipe quantity in p_from by this to get p_to. NULL when the units cannot convert.';

SET default_tablespace = '';

SET default_table_access_method = heap;

--
-- Name: cart_items; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.cart_items (
    cart_id bigint NOT NULL,
    menu_item_id bigint NOT NULL,
    quantity smallint DEFAULT 1 NOT NULL,
    note character varying(300),
    added_at timestamp with time zone DEFAULT now() NOT NULL,
    updated_at timestamp with time zone DEFAULT now() NOT NULL,
    CONSTRAINT chk_cart_items_quantity CHECK (((quantity >= 1) AND (quantity <= 100)))
);

--
-- Name: TABLE cart_items; Type: COMMENT; Schema: public; Owner: -
--

COMMENT ON TABLE public.cart_items IS 'Junction table: carts M:N menu_items, with quantity. No price: frozen only at checkout.';

--
-- Name: carts; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.carts (
    id bigint NOT NULL,
    customer_id bigint NOT NULL,
    order_type character varying(10) DEFAULT 'DELIVERY'::character varying NOT NULL,
    status character varying(12) DEFAULT 'ACTIVE'::character varying NOT NULL,
    note character varying(500),
    order_id bigint,
    checked_out_at timestamp with time zone,
    created_at timestamp with time zone DEFAULT now() NOT NULL,
    updated_at timestamp with time zone DEFAULT now() NOT NULL,
    created_by bigint,
    updated_by bigint,
    CONSTRAINT chk_carts_checked_out CHECK ((((status)::text = 'CHECKED_OUT'::text) = (checked_out_at IS NOT NULL))),
    CONSTRAINT chk_carts_checkout_time CHECK (((checked_out_at IS NULL) OR (checked_out_at >= created_at))),
    CONSTRAINT chk_carts_order_link CHECK (((order_id IS NULL) OR ((status)::text = 'CHECKED_OUT'::text))),
    CONSTRAINT chk_carts_order_type CHECK (((order_type)::text = ANY ((ARRAY['TAKEAWAY'::character varying, 'DELIVERY'::character varying])::text[]))),
    CONSTRAINT chk_carts_status CHECK (((status)::text = ANY ((ARRAY['ACTIVE'::character varying, 'CHECKED_OUT'::character varying, 'ABANDONED'::character varying])::text[])))
);

--
-- Name: TABLE carts; Type: COMMENT; Schema: public; Owner: -
--

COMMENT ON TABLE public.carts IS 'Online shopping cart of a customer (TAKEAWAY or DELIVERY). One ACTIVE cart per customer.';

--
-- Name: COLUMN carts.order_id; Type: COMMENT; Schema: public; Owner: -
--

COMMENT ON COLUMN public.carts.order_id IS 'Order created from this cart by fn_checkout_cart().';

--
-- Name: COLUMN carts.updated_at; Type: COMMENT; Schema: public; Owner: -
--

COMMENT ON COLUMN public.carts.updated_at IS 'Last activity: also bumped when cart items change. Used to abandon stale carts.';

--
-- Name: carts_id_seq; Type: SEQUENCE; Schema: public; Owner: -
--

ALTER TABLE public.carts ALTER COLUMN id ADD GENERATED ALWAYS AS IDENTITY (
    SEQUENCE NAME public.carts_id_seq
    START WITH 1
    INCREMENT BY 1
    NO MINVALUE
    NO MAXVALUE
    CACHE 1
);

--
-- Name: categories; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.categories (
    id bigint NOT NULL,
    name character varying(255) NOT NULL,
    slug character varying(80) NOT NULL,
    description character varying(500),
    parent_category_id bigint,
    display_order integer DEFAULT 0 NOT NULL,
    image_url character varying(500),
    is_active boolean DEFAULT true NOT NULL,
    deleted_at timestamp with time zone,
    created_at timestamp with time zone DEFAULT now() NOT NULL,
    updated_at timestamp with time zone DEFAULT now() NOT NULL,
    created_by bigint,
    updated_by bigint,
    CONSTRAINT chk_categories_display_order CHECK (((display_order >= 0) AND (display_order <= 999))),
    CONSTRAINT chk_categories_not_own_parent CHECK (((parent_category_id IS NULL) OR (parent_category_id <> id))),
    CONSTRAINT chk_categories_slug CHECK (((slug)::text ~ '^[a-z0-9]+(-[a-z0-9]+)*$'::text)),
    CONSTRAINT chk_categories_soft_delete CHECK (((deleted_at IS NULL) OR (is_active = false)))
);

--
-- Name: TABLE categories; Type: COMMENT; Schema: public; Owner: -
--

COMMENT ON TABLE public.categories IS 'Groups dishes on the menu; parent_category_id allows sub-categories. Soft delete.';

--
-- Name: categories_id_seq; Type: SEQUENCE; Schema: public; Owner: -
--

ALTER TABLE public.categories ALTER COLUMN id ADD GENERATED ALWAYS AS IDENTITY (
    SEQUENCE NAME public.categories_id_seq
    START WITH 1
    INCREMENT BY 1
    NO MINVALUE
    NO MAXVALUE
    CACHE 1
);

--
-- Name: customer_profiles; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.customer_profiles (
    user_id bigint NOT NULL,
    date_of_birth date,
    default_address character varying(255),
    loyalty_points integer DEFAULT 0 NOT NULL,
    dietary_note character varying(255),
    marketing_opt_in boolean DEFAULT false NOT NULL,
    created_at timestamp with time zone DEFAULT now() NOT NULL,
    updated_at timestamp with time zone DEFAULT now() NOT NULL,
    created_by bigint,
    updated_by bigint,
    CONSTRAINT chk_customer_dob CHECK (((date_of_birth IS NULL) OR ((date_of_birth >= '1900-01-01'::date) AND (date_of_birth <= CURRENT_DATE)))),
    CONSTRAINT chk_customer_loyalty CHECK ((loyalty_points >= 0))
);

--
-- Name: TABLE customer_profiles; Type: COMMENT; Schema: public; Owner: -
--

COMMENT ON TABLE public.customer_profiles IS '1:1 extension of users for customers (loyalty, preferences).';

--
-- Name: COLUMN customer_profiles.date_of_birth; Type: COMMENT; Schema: public; Owner: -
--

COMMENT ON COLUMN public.customer_profiles.date_of_birth IS 'Optional; only used for birthday offers.';

--
-- Name: delivery_order_items; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.delivery_order_items (
    id bigint NOT NULL,
    line_total bigint NOT NULL,
    product_name character varying(120) NOT NULL,
    quantity integer NOT NULL,
    unit_price bigint NOT NULL,
    order_id bigint NOT NULL
);

--
-- Name: delivery_order_items_id_seq; Type: SEQUENCE; Schema: public; Owner: -
--

ALTER TABLE public.delivery_order_items ALTER COLUMN id ADD GENERATED BY DEFAULT AS IDENTITY (
    SEQUENCE NAME public.delivery_order_items_id_seq
    START WITH 1
    INCREMENT BY 1
    NO MINVALUE
    NO MAXVALUE
    CACHE 1
);

--
-- Name: delivery_orders; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.delivery_orders (
    id bigint NOT NULL,
    address character varying(500) NOT NULL,
    created_at timestamp(6) with time zone NOT NULL,
    customer_name character varying(120) NOT NULL,
    note character varying(1000),
    phone character varying(25) NOT NULL,
    status character varying(20) NOT NULL,
    total_amount bigint NOT NULL,
    CONSTRAINT delivery_orders_status_check CHECK (((status)::text = ANY ((ARRAY['PENDING'::character varying, 'CONFIRMED'::character varying])::text[])))
);

--
-- Name: delivery_orders_id_seq; Type: SEQUENCE; Schema: public; Owner: -
--

ALTER TABLE public.delivery_orders ALTER COLUMN id ADD GENERATED BY DEFAULT AS IDENTITY (
    SEQUENCE NAME public.delivery_orders_id_seq
    START WITH 1
    INCREMENT BY 1
    NO MINVALUE
    NO MAXVALUE
    CACHE 1
);

--
-- Name: ingredients; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.ingredients (
    id bigint NOT NULL,
    name character varying(255) NOT NULL,
    unit character varying(255) NOT NULL,
    stock_quantity numeric(14,3) DEFAULT 0 NOT NULL,
    reorder_level numeric(14,3) DEFAULT 0 NOT NULL,
    cost_per_unit numeric(38,2) DEFAULT 0 NOT NULL,
    supplier_id bigint,
    last_restocked_at timestamp with time zone,
    is_active boolean DEFAULT true NOT NULL,
    deleted_at timestamp with time zone,
    created_at timestamp with time zone DEFAULT now() NOT NULL,
    updated_at timestamp with time zone DEFAULT now() NOT NULL,
    created_by bigint,
    updated_by bigint,
    category character varying(255),
    sku character varying(255),
    CONSTRAINT chk_ingredients_cost CHECK ((cost_per_unit >= (0)::numeric)),
    CONSTRAINT chk_ingredients_reorder CHECK ((reorder_level >= (0)::numeric)),
    CONSTRAINT chk_ingredients_soft_delete CHECK (((deleted_at IS NULL) OR (is_active = false))),
    CONSTRAINT chk_ingredients_stock CHECK ((stock_quantity >= (0)::numeric)),
    CONSTRAINT chk_ingredients_unit CHECK (((unit)::text = ANY (ARRAY[('g'::character varying)::text, ('kg'::character varying)::text, ('ml'::character varying)::text, ('l'::character varying)::text, ('pcs'::character varying)::text, ('bunch'::character varying)::text])))
);

--
-- Name: TABLE ingredients; Type: COMMENT; Schema: public; Owner: -
--

COMMENT ON TABLE public.ingredients IS 'Kitchen stock items. Soft delete.';

--
-- Name: ingredients_id_seq; Type: SEQUENCE; Schema: public; Owner: -
--

ALTER TABLE public.ingredients ALTER COLUMN id ADD GENERATED ALWAYS AS IDENTITY (
    SEQUENCE NAME public.ingredients_id_seq
    START WITH 1
    INCREMENT BY 1
    NO MINVALUE
    NO MAXVALUE
    CACHE 1
);

--
-- Name: inventory_transactions; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.inventory_transactions (
    id bigint NOT NULL,
    created_at timestamp(6) with time zone NOT NULL,
    created_by bigint,
    note character varying(255),
    quantity_after numeric(14,3) NOT NULL,
    quantity_change numeric(14,3) NOT NULL,
    type character varying(255) NOT NULL,
    ingredient_id bigint NOT NULL,
    order_item_id bigint,
    CONSTRAINT inventory_transactions_type_check CHECK (((type)::text = ANY ((ARRAY['INITIAL'::character varying, 'RESTOCK'::character varying, 'WASTE'::character varying, 'ADJUSTMENT'::character varying, 'USAGE'::character varying, 'RETURN'::character varying])::text[])))
);

--
-- Name: COLUMN inventory_transactions.order_item_id; Type: COMMENT; Schema: public; Owner: -
--

COMMENT ON COLUMN public.inventory_transactions.order_item_id IS 'Order item a USAGE (placed) or RETURN (cancelled) movement belongs to. NULL for manual movements.';

--
-- Name: inventory_transactions_id_seq; Type: SEQUENCE; Schema: public; Owner: -
--

ALTER TABLE public.inventory_transactions ALTER COLUMN id ADD GENERATED BY DEFAULT AS IDENTITY (
    SEQUENCE NAME public.inventory_transactions_id_seq
    START WITH 1
    INCREMENT BY 1
    NO MINVALUE
    NO MAXVALUE
    CACHE 1
);

--
-- Name: menu_item_ingredients; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.menu_item_ingredients (
    menu_item_id bigint NOT NULL,
    ingredient_id bigint NOT NULL,
    quantity_required numeric(10,3) NOT NULL,
    unit character varying(10) NOT NULL,
    is_optional boolean DEFAULT false NOT NULL,
    created_at timestamp with time zone DEFAULT now() NOT NULL,
    CONSTRAINT chk_mii_quantity CHECK ((quantity_required > (0)::numeric)),
    CONSTRAINT chk_mii_unit CHECK (((unit)::text = ANY ((ARRAY['g'::character varying, 'kg'::character varying, 'ml'::character varying, 'l'::character varying, 'pcs'::character varying, 'bunch'::character varying])::text[])))
);

--
-- Name: TABLE menu_item_ingredients; Type: COMMENT; Schema: public; Owner: -
--

COMMENT ON TABLE public.menu_item_ingredients IS 'Junction table: recipe — how much of each ingredient one portion of a dish uses.';

--
-- Name: menu_items; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.menu_items (
    id bigint NOT NULL,
    sku character varying(10) NOT NULL,
    name character varying(120) NOT NULL,
    description character varying(255),
    category_id bigint NOT NULL,
    price numeric(12,2) NOT NULL,
    cost_price numeric(38,2) DEFAULT 0 NOT NULL,
    preparation_time_minutes integer DEFAULT 10 NOT NULL,
    calories integer,
    is_vegetarian boolean DEFAULT false NOT NULL,
    is_spicy boolean DEFAULT false NOT NULL,
    spice_level smallint DEFAULT 0 NOT NULL,
    is_available boolean DEFAULT true NOT NULL,
    image_url character varying(255),
    is_active boolean DEFAULT true NOT NULL,
    deleted_at timestamp with time zone,
    created_at timestamp with time zone DEFAULT now() NOT NULL,
    updated_at timestamp with time zone DEFAULT now() NOT NULL,
    created_by bigint,
    updated_by bigint,
    advance_order_hours smallint DEFAULT 0 NOT NULL,
    CONSTRAINT chk_menu_items_calories CHECK (((calories IS NULL) OR ((calories >= 0) AND (calories <= 5000)))),
    CONSTRAINT chk_menu_items_cost_price CHECK (((cost_price >= (0)::numeric) AND (cost_price <= price))),
    CONSTRAINT chk_menu_items_prep_time CHECK (((preparation_time_minutes >= 1) AND (preparation_time_minutes <= 180))),
    CONSTRAINT chk_menu_items_price CHECK ((price > (0)::numeric)),
    CONSTRAINT chk_menu_items_sku CHECK (((sku)::text ~ '^[A-Z]{2,4}-[0-9]{3,4}$'::text)),
    CONSTRAINT chk_menu_items_soft_delete CHECK (((deleted_at IS NULL) OR (is_active = false))),
    CONSTRAINT chk_menu_items_spice CHECK ((((spice_level >= 0) AND (spice_level <= 5)) AND (is_spicy OR (spice_level = 0))))
);

--
-- Name: TABLE menu_items; Type: COMMENT; Schema: public; Owner: -
--

COMMENT ON TABLE public.menu_items IS 'Dishes and drinks. Soft delete.';

--
-- Name: COLUMN menu_items.sku; Type: COMMENT; Schema: public; Owner: -
--

COMMENT ON COLUMN public.menu_items.sku IS 'Stock Keeping Unit: short, stable internal code (e.g. NDL-001) used on POS, kitchen tickets and reports.';

--
-- Name: menu_items_id_seq; Type: SEQUENCE; Schema: public; Owner: -
--

ALTER TABLE public.menu_items ALTER COLUMN id ADD GENERATED ALWAYS AS IDENTITY (
    SEQUENCE NAME public.menu_items_id_seq
    START WITH 1
    INCREMENT BY 1
    NO MINVALUE
    NO MAXVALUE
    CACHE 1
);

--
-- Name: order_deliveries; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.order_deliveries (
    order_id bigint NOT NULL,
    recipient_name character varying(100) NOT NULL,
    recipient_phone character varying(15) NOT NULL,
    delivery_address character varying(255) NOT NULL,
    shipper_name character varying(100),
    estimated_delivery_at timestamp with time zone,
    delivered_at timestamp with time zone,
    created_at timestamp with time zone DEFAULT now() NOT NULL,
    updated_at timestamp with time zone DEFAULT now() NOT NULL,
    created_by bigint,
    updated_by bigint,
    CONSTRAINT chk_deliveries_phone CHECK (((recipient_phone)::text ~ '^\+?[0-9]{9,14}$'::text))
);

--
-- Name: TABLE order_deliveries; Type: COMMENT; Schema: public; Owner: -
--

COMMENT ON TABLE public.order_deliveries IS '1:1 extension of orders, only for DELIVERY orders.';

--
-- Name: order_items; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.order_items (
    id bigint NOT NULL,
    order_id bigint NOT NULL,
    menu_item_id bigint NOT NULL,
    quantity smallint NOT NULL,
    unit_price numeric(12,2) NOT NULL,
    line_total numeric(12,2) GENERATED ALWAYS AS (((quantity)::numeric * unit_price)) STORED,
    kitchen_status character varying(10) DEFAULT 'QUEUED'::character varying NOT NULL,
    cook_id bigint,
    note character varying(300),
    started_at timestamp with time zone,
    ready_at timestamp with time zone,
    created_at timestamp with time zone DEFAULT now() NOT NULL,
    updated_at timestamp with time zone DEFAULT now() NOT NULL,
    created_by bigint,
    updated_by bigint,
    CONSTRAINT chk_order_items_quantity CHECK (((quantity >= 1) AND (quantity <= 100))),
    CONSTRAINT chk_order_items_status CHECK (((kitchen_status)::text = ANY ((ARRAY['QUEUED'::character varying, 'COOKING'::character varying, 'READY'::character varying, 'SERVED'::character varying, 'CANCELLED'::character varying])::text[]))),
    CONSTRAINT chk_order_items_times CHECK (((ready_at IS NULL) OR (started_at IS NULL) OR (ready_at >= started_at))),
    CONSTRAINT chk_order_items_unit_price CHECK ((unit_price >= (0)::numeric))
);

--
-- Name: TABLE order_items; Type: COMMENT; Schema: public; Owner: -
--

COMMENT ON TABLE public.order_items IS 'Order lines; also the kitchen ticket queue.';

--
-- Name: COLUMN order_items.unit_price; Type: COMMENT; Schema: public; Owner: -
--

COMMENT ON COLUMN public.order_items.unit_price IS 'SNAPSHOT: menu price of one portion when ordered (menu prices change later).';

--
-- Name: COLUMN order_items.line_total; Type: COMMENT; Schema: public; Owner: -
--

COMMENT ON COLUMN public.order_items.line_total IS 'GENERATED: quantity * unit_price — what this line adds to the bill.';

--
-- Name: order_items_id_seq; Type: SEQUENCE; Schema: public; Owner: -
--

ALTER TABLE public.order_items ALTER COLUMN id ADD GENERATED ALWAYS AS IDENTITY (
    SEQUENCE NAME public.order_items_id_seq
    START WITH 1
    INCREMENT BY 1
    NO MINVALUE
    NO MAXVALUE
    CACHE 1
);

--
-- Name: orders; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.orders (
    id bigint NOT NULL,
    order_code character varying(20) NOT NULL,
    order_type character varying(10) DEFAULT 'DINE_IN'::character varying NOT NULL,
    status character varying(10) DEFAULT 'PENDING'::character varying NOT NULL,
    payment_status character varying(15) DEFAULT 'UNPAID'::character varying NOT NULL,
    customer_id bigint,
    cashier_id bigint,
    table_id bigint,
    reservation_id bigint,
    guest_count smallint,
    subtotal numeric(12,2) DEFAULT 0 NOT NULL,
    tax_rate numeric(5,4) DEFAULT 0.08 NOT NULL,
    tax_amount numeric(12,2) GENERATED ALWAYS AS (round((subtotal * tax_rate), 2)) STORED,
    discount_amount numeric(12,2) DEFAULT 0 NOT NULL,
    total_amount numeric(12,2) GENERATED ALWAYS AS (GREATEST(((subtotal + round((subtotal * tax_rate), 2)) - discount_amount), (0)::numeric)) STORED,
    note character varying(500),
    ordered_at timestamp with time zone DEFAULT now() NOT NULL,
    completed_at timestamp with time zone,
    cancelled_at timestamp with time zone,
    cancel_reason character varying(500),
    created_at timestamp with time zone DEFAULT now() NOT NULL,
    updated_at timestamp with time zone DEFAULT now() NOT NULL,
    created_by bigint,
    updated_by bigint,
    CONSTRAINT chk_orders_amounts CHECK (((subtotal >= (0)::numeric) AND (discount_amount >= (0)::numeric))),
    CONSTRAINT chk_orders_cancel CHECK ((((status)::text = 'CANCELLED'::text) = (cancelled_at IS NOT NULL))),
    CONSTRAINT chk_orders_cancel_unpaid CHECK ((((status)::text <> 'CANCELLED'::text) OR ((payment_status)::text = ANY ((ARRAY['UNPAID'::character varying, 'REFUNDED'::character varying])::text[])))),
    CONSTRAINT chk_orders_code CHECK (((order_code)::text ~ '^ORD-[0-9]{8}-[0-9]{4}$'::text)),
    CONSTRAINT chk_orders_completed CHECK ((((status)::text = 'COMPLETED'::text) = (completed_at IS NOT NULL))),
    CONSTRAINT chk_orders_completed_time CHECK (((completed_at IS NULL) OR (completed_at >= ordered_at))),
    CONSTRAINT chk_orders_dine_in_guests CHECK ((((order_type)::text = 'DINE_IN'::text) = (guest_count IS NOT NULL))),
    CONSTRAINT chk_orders_dine_in_table CHECK ((((order_type)::text = 'DINE_IN'::text) = (table_id IS NOT NULL))),
    CONSTRAINT chk_orders_guest_count CHECK (((guest_count IS NULL) OR ((guest_count >= 1) AND (guest_count <= 50)))),
    CONSTRAINT chk_orders_payment_status CHECK (((payment_status)::text = ANY ((ARRAY['UNPAID'::character varying, 'PARTIALLY_PAID'::character varying, 'PAID'::character varying, 'REFUNDED'::character varying])::text[]))),
    CONSTRAINT chk_orders_reservation CHECK (((reservation_id IS NULL) OR ((order_type)::text = 'DINE_IN'::text))),
    CONSTRAINT chk_orders_status CHECK (((status)::text = ANY ((ARRAY['PENDING'::character varying, 'CONFIRMED'::character varying, 'PREPARING'::character varying, 'READY'::character varying, 'SERVED'::character varying, 'COMPLETED'::character varying, 'CANCELLED'::character varying])::text[]))),
    CONSTRAINT chk_orders_tax_rate CHECK (((tax_rate >= (0)::numeric) AND (tax_rate <= (1)::numeric))),
    CONSTRAINT chk_orders_type CHECK (((order_type)::text = ANY ((ARRAY['DINE_IN'::character varying, 'TAKEAWAY'::character varying, 'DELIVERY'::character varying])::text[])))
);

--
-- Name: TABLE orders; Type: COMMENT; Schema: public; Owner: -
--

COMMENT ON TABLE public.orders IS 'Customer orders; fields common to dine-in, takeaway and delivery.';

--
-- Name: COLUMN orders.payment_status; Type: COMMENT; Schema: public; Owner: -
--

COMMENT ON COLUMN public.orders.payment_status IS 'DENORMALIZED: derived from payments; maintained by fn_refresh_order().';

--
-- Name: COLUMN orders.subtotal; Type: COMMENT; Schema: public; Owner: -
--

COMMENT ON COLUMN public.orders.subtotal IS 'DENORMALIZED: SUM(order_items.line_total) of non-cancelled lines; maintained by fn_refresh_order().';

--
-- Name: COLUMN orders.tax_amount; Type: COMMENT; Schema: public; Owner: -
--

COMMENT ON COLUMN public.orders.tax_amount IS 'GENERATED: ROUND(subtotal * tax_rate, 2).';

--
-- Name: COLUMN orders.total_amount; Type: COMMENT; Schema: public; Owner: -
--

COMMENT ON COLUMN public.orders.total_amount IS 'GENERATED: subtotal + tax_amount - discount_amount (never below 0).';

--
-- Name: orders_id_seq; Type: SEQUENCE; Schema: public; Owner: -
--

ALTER TABLE public.orders ALTER COLUMN id ADD GENERATED ALWAYS AS IDENTITY (
    SEQUENCE NAME public.orders_id_seq
    START WITH 1
    INCREMENT BY 1
    NO MINVALUE
    NO MAXVALUE
    CACHE 1
);

--
-- Name: payments; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.payments (
    id bigint NOT NULL,
    payment_code character varying(20) NOT NULL,
    order_id bigint NOT NULL,
    method character varying(15) NOT NULL,
    amount numeric(12,2) NOT NULL,
    amount_received numeric(12,2) NOT NULL,
    change_amount numeric(12,2) GENERATED ALWAYS AS ((amount_received - amount)) STORED,
    status character varying(10) DEFAULT 'PENDING'::character varying NOT NULL,
    transaction_ref character varying(100),
    received_by bigint,
    paid_at timestamp with time zone,
    refunded_at timestamp with time zone,
    note character varying(300),
    created_at timestamp with time zone DEFAULT now() NOT NULL,
    updated_at timestamp with time zone DEFAULT now() NOT NULL,
    created_by bigint,
    updated_by bigint,
    CONSTRAINT chk_payments_amount CHECK ((amount > (0)::numeric)),
    CONSTRAINT chk_payments_code CHECK (((payment_code)::text ~ '^PAY-[0-9]{8}-[0-9]{4}$'::text)),
    CONSTRAINT chk_payments_method CHECK (((method)::text = ANY ((ARRAY['CASH'::character varying, 'CARD'::character varying, 'E_WALLET'::character varying, 'BANK_TRANSFER'::character varying])::text[]))),
    CONSTRAINT chk_payments_noncash CHECK ((((method)::text = 'CASH'::text) OR (amount_received = amount))),
    CONSTRAINT chk_payments_paid_at CHECK ((((status)::text = ANY ((ARRAY['PENDING'::character varying, 'FAILED'::character varying])::text[])) OR (paid_at IS NOT NULL))),
    CONSTRAINT chk_payments_received CHECK ((amount_received >= amount)),
    CONSTRAINT chk_payments_refund CHECK ((((status)::text = 'REFUNDED'::text) = (refunded_at IS NOT NULL))),
    CONSTRAINT chk_payments_status CHECK (((status)::text = ANY ((ARRAY['PENDING'::character varying, 'SUCCESS'::character varying, 'FAILED'::character varying, 'REFUNDED'::character varying])::text[]))),
    CONSTRAINT chk_payments_tx_ref CHECK ((((method)::text = 'CASH'::text) OR ((status)::text <> 'SUCCESS'::text) OR (transaction_ref IS NOT NULL)))
);

--
-- Name: TABLE payments; Type: COMMENT; Schema: public; Owner: -
--

COMMENT ON TABLE public.payments IS 'Payments against orders (several per order allowed).';

--
-- Name: COLUMN payments.change_amount; Type: COMMENT; Schema: public; Owner: -
--

COMMENT ON COLUMN public.payments.change_amount IS 'GENERATED: amount_received - amount (cash change).';

--
-- Name: payments_id_seq; Type: SEQUENCE; Schema: public; Owner: -
--

ALTER TABLE public.payments ALTER COLUMN id ADD GENERATED ALWAYS AS IDENTITY (
    SEQUENCE NAME public.payments_id_seq
    START WITH 1
    INCREMENT BY 1
    NO MINVALUE
    NO MAXVALUE
    CACHE 1
);

--
-- Name: permissions; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.permissions (
    id bigint NOT NULL,
    code character varying(50) NOT NULL,
    module character varying(20) NOT NULL,
    description character varying(255) NOT NULL,
    created_at timestamp with time zone DEFAULT now() NOT NULL,
    updated_at timestamp with time zone DEFAULT now() NOT NULL,
    created_by bigint,
    updated_by bigint,
    CONSTRAINT chk_permissions_code CHECK (((code)::text ~ '^[A-Z]+(_[A-Z]+)+$'::text)),
    CONSTRAINT chk_permissions_module CHECK (((module)::text = ANY ((ARRAY['USER'::character varying, 'MENU'::character varying, 'INVENTORY'::character varying, 'TABLE'::character varying, 'RESERVATION'::character varying, 'ORDER'::character varying, 'KITCHEN'::character varying, 'PAYMENT'::character varying, 'REVIEW'::character varying, 'REPORT'::character varying])::text[])))
);

--
-- Name: TABLE permissions; Type: COMMENT; Schema: public; Owner: -
--

COMMENT ON TABLE public.permissions IS 'Fine-grained actions; loaded as Spring Security authorities.';

--
-- Name: permissions_id_seq; Type: SEQUENCE; Schema: public; Owner: -
--

ALTER TABLE public.permissions ALTER COLUMN id ADD GENERATED ALWAYS AS IDENTITY (
    SEQUENCE NAME public.permissions_id_seq
    START WITH 1
    INCREMENT BY 1
    NO MINVALUE
    NO MAXVALUE
    CACHE 1
);

--
-- Name: refresh_tokens; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.refresh_tokens (
    id bigint NOT NULL,
    created_at timestamp(6) with time zone NOT NULL,
    expires_at timestamp(6) with time zone NOT NULL,
    revoked boolean NOT NULL,
    token_hash character varying(64) NOT NULL,
    user_id bigint NOT NULL
);

--
-- Name: refresh_tokens_id_seq; Type: SEQUENCE; Schema: public; Owner: -
--

ALTER TABLE public.refresh_tokens ALTER COLUMN id ADD GENERATED BY DEFAULT AS IDENTITY (
    SEQUENCE NAME public.refresh_tokens_id_seq
    START WITH 1
    INCREMENT BY 1
    NO MINVALUE
    NO MAXVALUE
    CACHE 1
);

--
-- Name: reservation_tables; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.reservation_tables (
    reservation_id bigint NOT NULL,
    table_id bigint NOT NULL,
    created_at timestamp with time zone DEFAULT now() NOT NULL
);

--
-- Name: TABLE reservation_tables; Type: COMMENT; Schema: public; Owner: -
--

COMMENT ON TABLE public.reservation_tables IS 'Junction table: reservations M:N restaurant_tables (joined tables for big parties).';

--
-- Name: reservations; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.reservations (
    id bigint NOT NULL,
    reservation_code character varying(20) NOT NULL,
    customer_id bigint,
    contact_name character varying(100) NOT NULL,
    contact_phone character varying(15) NOT NULL,
    party_size smallint NOT NULL,
    start_time timestamp with time zone NOT NULL,
    end_time timestamp with time zone NOT NULL,
    status character varying(10) DEFAULT 'PENDING'::character varying NOT NULL,
    special_request character varying(500),
    deposit_amount numeric(12,2) DEFAULT 0 NOT NULL,
    cancelled_at timestamp with time zone,
    cancel_reason character varying(500),
    created_at timestamp with time zone DEFAULT now() NOT NULL,
    updated_at timestamp with time zone DEFAULT now() NOT NULL,
    created_by bigint,
    updated_by bigint,
    CONSTRAINT chk_reservations_cancel CHECK ((((status)::text = 'CANCELLED'::text) = (cancelled_at IS NOT NULL))),
    CONSTRAINT chk_reservations_code CHECK (((reservation_code)::text ~ '^RSV-[0-9]{8}-[0-9]{4}$'::text)),
    CONSTRAINT chk_reservations_deposit CHECK ((deposit_amount >= (0)::numeric)),
    CONSTRAINT chk_reservations_duration CHECK (((end_time - start_time) <= '06:00:00'::interval)),
    CONSTRAINT chk_reservations_party_size CHECK (((party_size >= 1) AND (party_size <= 50))),
    CONSTRAINT chk_reservations_phone CHECK (((contact_phone)::text ~ '^\+?[0-9]{9,14}$'::text)),
    CONSTRAINT chk_reservations_status CHECK (((status)::text = ANY ((ARRAY['PENDING'::character varying, 'CONFIRMED'::character varying, 'SEATED'::character varying, 'COMPLETED'::character varying, 'CANCELLED'::character varying, 'NO_SHOW'::character varying])::text[]))),
    CONSTRAINT chk_reservations_time CHECK ((end_time > start_time))
);

--
-- Name: TABLE reservations; Type: COMMENT; Schema: public; Owner: -
--

COMMENT ON TABLE public.reservations IS 'Dine-in table bookings; overlap prevented by triggers.';

--
-- Name: reservations_id_seq; Type: SEQUENCE; Schema: public; Owner: -
--

ALTER TABLE public.reservations ALTER COLUMN id ADD GENERATED ALWAYS AS IDENTITY (
    SEQUENCE NAME public.reservations_id_seq
    START WITH 1
    INCREMENT BY 1
    NO MINVALUE
    NO MAXVALUE
    CACHE 1
);

--
-- Name: restaurant_tables; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.restaurant_tables (
    id bigint NOT NULL,
    table_number character varying(5) NOT NULL,
    capacity smallint NOT NULL,
    zone character varying(10) DEFAULT 'INDOOR'::character varying NOT NULL,
    floor smallint DEFAULT 1 NOT NULL,
    status character varying(15) DEFAULT 'AVAILABLE'::character varying NOT NULL,
    has_power_outlet boolean DEFAULT false NOT NULL,
    is_wheelchair_accessible boolean DEFAULT false NOT NULL,
    note character varying(500),
    is_active boolean DEFAULT true NOT NULL,
    deleted_at timestamp with time zone,
    created_at timestamp with time zone DEFAULT now() NOT NULL,
    updated_at timestamp with time zone DEFAULT now() NOT NULL,
    created_by bigint,
    updated_by bigint,
    CONSTRAINT chk_tables_capacity CHECK (((capacity >= 1) AND (capacity <= 20))),
    CONSTRAINT chk_tables_floor CHECK (((floor >= 1) AND (floor <= 5))),
    CONSTRAINT chk_tables_number CHECK (((table_number)::text ~ '^T[0-9]{2,3}$'::text)),
    CONSTRAINT chk_tables_soft_delete CHECK (((deleted_at IS NULL) OR (is_active = false))),
    CONSTRAINT chk_tables_status CHECK (((status)::text = ANY ((ARRAY['AVAILABLE'::character varying, 'OCCUPIED'::character varying, 'RESERVED'::character varying, 'CLEANING'::character varying, 'OUT_OF_SERVICE'::character varying])::text[]))),
    CONSTRAINT chk_tables_zone CHECK (((zone)::text = ANY ((ARRAY['INDOOR'::character varying, 'OUTDOOR'::character varying, 'VIP'::character varying, 'BAR'::character varying, 'ROOFTOP'::character varying])::text[])))
);

--
-- Name: TABLE restaurant_tables; Type: COMMENT; Schema: public; Owner: -
--

COMMENT ON TABLE public.restaurant_tables IS 'Physical dining tables. Soft delete.';

--
-- Name: restaurant_tables_id_seq; Type: SEQUENCE; Schema: public; Owner: -
--

ALTER TABLE public.restaurant_tables ALTER COLUMN id ADD GENERATED ALWAYS AS IDENTITY (
    SEQUENCE NAME public.restaurant_tables_id_seq
    START WITH 1
    INCREMENT BY 1
    NO MINVALUE
    NO MAXVALUE
    CACHE 1
);

--
-- Name: reviews; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.reviews (
    id bigint NOT NULL,
    order_item_id bigint NOT NULL,
    rating smallint NOT NULL,
    comment character varying(1000),
    is_visible boolean DEFAULT true NOT NULL,
    created_at timestamp with time zone DEFAULT now() NOT NULL,
    updated_at timestamp with time zone DEFAULT now() NOT NULL,
    created_by bigint,
    updated_by bigint,
    CONSTRAINT chk_reviews_rating CHECK (((rating >= 1) AND (rating <= 5)))
);

--
-- Name: TABLE reviews; Type: COMMENT; Schema: public; Owner: -
--

COMMENT ON TABLE public.reviews IS 'One review per ordered line; reviewer and dish are derived via order_item_id.';

--
-- Name: reviews_id_seq; Type: SEQUENCE; Schema: public; Owner: -
--

ALTER TABLE public.reviews ALTER COLUMN id ADD GENERATED ALWAYS AS IDENTITY (
    SEQUENCE NAME public.reviews_id_seq
    START WITH 1
    INCREMENT BY 1
    NO MINVALUE
    NO MAXVALUE
    CACHE 1
);

--
-- Name: role_permissions; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.role_permissions (
    role_id bigint NOT NULL,
    permission_id bigint NOT NULL,
    granted_at timestamp with time zone DEFAULT now() NOT NULL,
    granted_by bigint
);

--
-- Name: TABLE role_permissions; Type: COMMENT; Schema: public; Owner: -
--

COMMENT ON TABLE public.role_permissions IS 'Junction table: roles M:N permissions.';

--
-- Name: roles; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.roles (
    id bigint NOT NULL,
    name character varying(50) NOT NULL,
    display_name character varying(100) NOT NULL,
    description character varying(500),
    is_staff boolean NOT NULL,
    is_active boolean DEFAULT true NOT NULL,
    created_at timestamp with time zone DEFAULT now() NOT NULL,
    updated_at timestamp with time zone DEFAULT now() NOT NULL,
    created_by bigint,
    updated_by bigint,
    CONSTRAINT chk_roles_name CHECK (((name)::text ~ '^[A-Z_]{3,20}$'::text))
);

--
-- Name: TABLE roles; Type: COMMENT; Schema: public; Owner: -
--

COMMENT ON TABLE public.roles IS 'One role per user. is_staff decides which profile table the user needs.';

--
-- Name: roles_id_seq; Type: SEQUENCE; Schema: public; Owner: -
--

ALTER TABLE public.roles ALTER COLUMN id ADD GENERATED ALWAYS AS IDENTITY (
    SEQUENCE NAME public.roles_id_seq
    START WITH 1
    INCREMENT BY 1
    NO MINVALUE
    NO MAXVALUE
    CACHE 1
);

--
-- Name: staff_profiles; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.staff_profiles (
    user_id bigint NOT NULL,
    employee_code character varying(10) NOT NULL,
    hire_date date NOT NULL,
    employment_type character varying(10) DEFAULT 'FULL_TIME'::character varying NOT NULL,
    monthly_salary numeric(12,2) NOT NULL,
    emergency_contact_name character varying(100),
    emergency_contact_phone character varying(15),
    termination_date date,
    created_at timestamp with time zone DEFAULT now() NOT NULL,
    updated_at timestamp with time zone DEFAULT now() NOT NULL,
    created_by bigint,
    updated_by bigint,
    CONSTRAINT chk_staff_emergency_phone CHECK (((emergency_contact_phone IS NULL) OR ((emergency_contact_phone)::text ~ '^\+?[0-9]{9,14}$'::text))),
    CONSTRAINT chk_staff_employee_code CHECK (((employee_code)::text ~ '^EMP-[0-9]{4}$'::text)),
    CONSTRAINT chk_staff_employment_type CHECK (((employment_type)::text = ANY ((ARRAY['FULL_TIME'::character varying, 'PART_TIME'::character varying])::text[]))),
    CONSTRAINT chk_staff_salary CHECK ((monthly_salary > (0)::numeric)),
    CONSTRAINT chk_staff_termination CHECK (((termination_date IS NULL) OR (termination_date >= hire_date)))
);

--
-- Name: TABLE staff_profiles; Type: COMMENT; Schema: public; Owner: -
--

COMMENT ON TABLE public.staff_profiles IS '1:1 extension of users for staff (employment data).';

--
-- Name: suppliers; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.suppliers (
    id bigint NOT NULL,
    name character varying(120) NOT NULL,
    contact_person character varying(100),
    phone character varying(15) NOT NULL,
    email character varying(120),
    address character varying(255),
    is_active boolean DEFAULT true NOT NULL,
    deleted_at timestamp with time zone,
    created_at timestamp with time zone DEFAULT now() NOT NULL,
    updated_at timestamp with time zone DEFAULT now() NOT NULL,
    created_by bigint,
    updated_by bigint,
    CONSTRAINT chk_suppliers_email CHECK (((email IS NULL) OR ((email)::text ~ '^[a-z0-9._%+-]+@[a-z0-9.-]+\.[a-z]{2,}$'::text))),
    CONSTRAINT chk_suppliers_phone CHECK (((phone)::text ~ '^\+?[0-9]{9,14}$'::text)),
    CONSTRAINT chk_suppliers_soft_delete CHECK (((deleted_at IS NULL) OR (is_active = false)))
);

--
-- Name: TABLE suppliers; Type: COMMENT; Schema: public; Owner: -
--

COMMENT ON TABLE public.suppliers IS 'Ingredient suppliers. Soft delete.';

--
-- Name: suppliers_id_seq; Type: SEQUENCE; Schema: public; Owner: -
--

ALTER TABLE public.suppliers ALTER COLUMN id ADD GENERATED ALWAYS AS IDENTITY (
    SEQUENCE NAME public.suppliers_id_seq
    START WITH 1
    INCREMENT BY 1
    NO MINVALUE
    NO MAXVALUE
    CACHE 1
);

--
-- Name: users; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.users (
    id bigint NOT NULL,
    role_id bigint NOT NULL,
    username character varying(50) NOT NULL,
    email character varying(120) NOT NULL,
    password_hash character varying(255) NOT NULL,
    full_name character varying(100) NOT NULL,
    phone character varying(15),
    avatar_url character varying(500),
    last_login_at timestamp with time zone,
    is_active boolean DEFAULT true NOT NULL,
    deleted_at timestamp with time zone,
    created_at timestamp with time zone DEFAULT now() NOT NULL,
    updated_at timestamp with time zone DEFAULT now() NOT NULL,
    created_by bigint,
    updated_by bigint,
    CONSTRAINT chk_users_email CHECK (((email)::text ~ '^[a-z0-9._%+-]+@[a-z0-9.-]+\.[a-z]{2,}$'::text)),
    CONSTRAINT chk_users_full_name CHECK ((length(TRIM(BOTH FROM full_name)) >= 2)),
    CONSTRAINT chk_users_password_hash CHECK (((password_hash)::text ~ '^\$2[aby]\$[0-9]{2}\$.{53}$'::text)),
    CONSTRAINT chk_users_phone CHECK (((phone IS NULL) OR ((phone)::text ~ '^\+?[0-9]{9,14}$'::text))),
    CONSTRAINT chk_users_soft_delete CHECK (((deleted_at IS NULL) OR (is_active = false))),
    CONSTRAINT chk_users_username CHECK (((username)::text ~ '^[a-z0-9_.]{3,30}$'::text))
);

--
-- Name: TABLE users; Type: COMMENT; Schema: public; Owner: -
--

COMMENT ON TABLE public.users IS 'Login account shared by staff and customers. Soft delete via is_active/deleted_at.';

--
-- Name: users_id_seq; Type: SEQUENCE; Schema: public; Owner: -
--

ALTER TABLE public.users ALTER COLUMN id ADD GENERATED ALWAYS AS IDENTITY (
    SEQUENCE NAME public.users_id_seq
    START WITH 1
    INCREMENT BY 1
    NO MINVALUE
    NO MAXVALUE
    CACHE 1
);

--
-- Name: v_cart_summary; Type: VIEW; Schema: public; Owner: -
--

CREATE VIEW public.v_cart_summary AS
SELECT
    NULL::bigint AS cart_id,
    NULL::bigint AS customer_id,
    NULL::character varying(10) AS order_type,
    NULL::character varying(12) AS status,
    NULL::integer AS line_count,
    NULL::integer AS item_count,
    NULL::numeric(12,2) AS estimated_subtotal,
    NULL::integer AS unavailable_lines,
    NULL::bigint AS order_id,
    NULL::timestamp with time zone AS created_at,
    NULL::timestamp with time zone AS last_activity_at;

--
-- Name: VIEW v_cart_summary; Type: COMMENT; Schema: public; Owner: -
--

COMMENT ON VIEW public.v_cart_summary IS 'Per cart: lines, items, estimated subtotal at current menu prices, unavailable lines.';

--
-- Name: v_menu_item_ratings; Type: VIEW; Schema: public; Owner: -
--

CREATE VIEW public.v_menu_item_ratings AS
 SELECT m.id AS menu_item_id,
    m.sku,
    m.name,
    count(r.id) AS review_count,
    COALESCE(round(avg(r.rating), 2), (0)::numeric) AS average_rating
   FROM ((public.menu_items m
     LEFT JOIN public.order_items oi ON ((oi.menu_item_id = m.id)))
     LEFT JOIN public.reviews r ON (((r.order_item_id = oi.id) AND r.is_visible)))
  GROUP BY m.id, m.sku, m.name;

--
-- Name: delivery_order_items delivery_order_items_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.delivery_order_items
    ADD CONSTRAINT delivery_order_items_pkey PRIMARY KEY (id);

--
-- Name: delivery_orders delivery_orders_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.delivery_orders
    ADD CONSTRAINT delivery_orders_pkey PRIMARY KEY (id);

--
-- Name: inventory_transactions inventory_transactions_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.inventory_transactions
    ADD CONSTRAINT inventory_transactions_pkey PRIMARY KEY (id);

--
-- Name: cart_items pk_cart_items; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.cart_items
    ADD CONSTRAINT pk_cart_items PRIMARY KEY (cart_id, menu_item_id);

--
-- Name: carts pk_carts; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.carts
    ADD CONSTRAINT pk_carts PRIMARY KEY (id);

--
-- Name: categories pk_categories; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.categories
    ADD CONSTRAINT pk_categories PRIMARY KEY (id);

--
-- Name: customer_profiles pk_customer_profiles; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.customer_profiles
    ADD CONSTRAINT pk_customer_profiles PRIMARY KEY (user_id);

--
-- Name: ingredients pk_ingredients; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.ingredients
    ADD CONSTRAINT pk_ingredients PRIMARY KEY (id);

--
-- Name: menu_item_ingredients pk_menu_item_ingredients; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.menu_item_ingredients
    ADD CONSTRAINT pk_menu_item_ingredients PRIMARY KEY (menu_item_id, ingredient_id);

--
-- Name: menu_items pk_menu_items; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.menu_items
    ADD CONSTRAINT pk_menu_items PRIMARY KEY (id);

--
-- Name: order_deliveries pk_order_deliveries; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.order_deliveries
    ADD CONSTRAINT pk_order_deliveries PRIMARY KEY (order_id);

--
-- Name: order_items pk_order_items; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.order_items
    ADD CONSTRAINT pk_order_items PRIMARY KEY (id);

--
-- Name: orders pk_orders; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.orders
    ADD CONSTRAINT pk_orders PRIMARY KEY (id);

--
-- Name: payments pk_payments; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.payments
    ADD CONSTRAINT pk_payments PRIMARY KEY (id);

--
-- Name: permissions pk_permissions; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.permissions
    ADD CONSTRAINT pk_permissions PRIMARY KEY (id);

--
-- Name: reservation_tables pk_reservation_tables; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.reservation_tables
    ADD CONSTRAINT pk_reservation_tables PRIMARY KEY (reservation_id, table_id);

--
-- Name: reservations pk_reservations; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.reservations
    ADD CONSTRAINT pk_reservations PRIMARY KEY (id);

--
-- Name: restaurant_tables pk_restaurant_tables; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.restaurant_tables
    ADD CONSTRAINT pk_restaurant_tables PRIMARY KEY (id);

--
-- Name: reviews pk_reviews; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.reviews
    ADD CONSTRAINT pk_reviews PRIMARY KEY (id);

--
-- Name: role_permissions pk_role_permissions; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.role_permissions
    ADD CONSTRAINT pk_role_permissions PRIMARY KEY (role_id, permission_id);

--
-- Name: roles pk_roles; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.roles
    ADD CONSTRAINT pk_roles PRIMARY KEY (id);

--
-- Name: staff_profiles pk_staff_profiles; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.staff_profiles
    ADD CONSTRAINT pk_staff_profiles PRIMARY KEY (user_id);

--
-- Name: suppliers pk_suppliers; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.suppliers
    ADD CONSTRAINT pk_suppliers PRIMARY KEY (id);

--
-- Name: users pk_users; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.users
    ADD CONSTRAINT pk_users PRIMARY KEY (id);

--
-- Name: refresh_tokens refresh_tokens_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.refresh_tokens
    ADD CONSTRAINT refresh_tokens_pkey PRIMARY KEY (id);

--
-- Name: refresh_tokens uko2mlirhldriil2y7krapq4frt; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.refresh_tokens
    ADD CONSTRAINT uko2mlirhldriil2y7krapq4frt UNIQUE (token_hash);

--
-- Name: carts uq_carts_order; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.carts
    ADD CONSTRAINT uq_carts_order UNIQUE (order_id);

--
-- Name: orders uq_orders_code; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.orders
    ADD CONSTRAINT uq_orders_code UNIQUE (order_code);

--
-- Name: payments uq_payments_code; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.payments
    ADD CONSTRAINT uq_payments_code UNIQUE (payment_code);

--
-- Name: permissions uq_permissions_code; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.permissions
    ADD CONSTRAINT uq_permissions_code UNIQUE (code);

--
-- Name: reservations uq_reservations_code; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.reservations
    ADD CONSTRAINT uq_reservations_code UNIQUE (reservation_code);

--
-- Name: reviews uq_reviews_order_item; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.reviews
    ADD CONSTRAINT uq_reviews_order_item UNIQUE (order_item_id);

--
-- Name: roles uq_roles_name; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.roles
    ADD CONSTRAINT uq_roles_name UNIQUE (name);

--
-- Name: staff_profiles uq_staff_profiles_employee_code; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.staff_profiles
    ADD CONSTRAINT uq_staff_profiles_employee_code UNIQUE (employee_code);

--
-- Name: idx_cart_items_menu_item; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_cart_items_menu_item ON public.cart_items USING btree (menu_item_id);

--
-- Name: idx_carts_created_by; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_carts_created_by ON public.carts USING btree (created_by);

--
-- Name: idx_carts_customer_created; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_carts_customer_created ON public.carts USING btree (customer_id, created_at DESC);

--
-- Name: idx_carts_status_updated; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_carts_status_updated ON public.carts USING btree (status, updated_at);

--
-- Name: idx_carts_updated_by; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_carts_updated_by ON public.carts USING btree (updated_by);

--
-- Name: idx_categories_active; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_categories_active ON public.categories USING btree (is_active);

--
-- Name: idx_categories_created_by; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_categories_created_by ON public.categories USING btree (created_by);

--
-- Name: idx_categories_parent_order; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_categories_parent_order ON public.categories USING btree (parent_category_id, display_order);

--
-- Name: idx_categories_updated_by; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_categories_updated_by ON public.categories USING btree (updated_by);

--
-- Name: idx_customer_birthday; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_customer_birthday ON public.customer_profiles USING btree (EXTRACT(month FROM date_of_birth)) WHERE (date_of_birth IS NOT NULL);

--
-- Name: idx_customer_created_by; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_customer_created_by ON public.customer_profiles USING btree (created_by);

--
-- Name: idx_customer_loyalty; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_customer_loyalty ON public.customer_profiles USING btree (loyalty_points DESC);

--
-- Name: idx_customer_updated_by; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_customer_updated_by ON public.customer_profiles USING btree (updated_by);

--
-- Name: idx_deliveries_created_by; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_deliveries_created_by ON public.order_deliveries USING btree (created_by);

--
-- Name: idx_deliveries_pending; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_deliveries_pending ON public.order_deliveries USING btree (estimated_delivery_at) WHERE (delivered_at IS NULL);

--
-- Name: idx_deliveries_updated_by; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_deliveries_updated_by ON public.order_deliveries USING btree (updated_by);

--
-- Name: idx_ingredients_active_stock; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_ingredients_active_stock ON public.ingredients USING btree (is_active, stock_quantity);

--
-- Name: idx_ingredients_created_by; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_ingredients_created_by ON public.ingredients USING btree (created_by);

--
-- Name: idx_ingredients_supplier; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_ingredients_supplier ON public.ingredients USING btree (supplier_id);

--
-- Name: idx_ingredients_unit; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_ingredients_unit ON public.ingredients USING btree (unit);

--
-- Name: idx_ingredients_updated_by; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_ingredients_updated_by ON public.ingredients USING btree (updated_by);

--
-- Name: idx_inventory_transactions_order_item; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_inventory_transactions_order_item ON public.inventory_transactions USING btree (order_item_id) WHERE (order_item_id IS NOT NULL);

--
-- Name: idx_menu_items_cat_active_price; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_menu_items_cat_active_price ON public.menu_items USING btree (category_id, is_active, price);

--
-- Name: idx_menu_items_created_at; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_menu_items_created_at ON public.menu_items USING btree (created_at DESC);

--
-- Name: idx_menu_items_created_by; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_menu_items_created_by ON public.menu_items USING btree (created_by);

--
-- Name: idx_menu_items_flags; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_menu_items_flags ON public.menu_items USING btree (is_available, is_vegetarian, is_spicy);

--
-- Name: idx_menu_items_price; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_menu_items_price ON public.menu_items USING btree (price) WHERE (deleted_at IS NULL);

--
-- Name: idx_menu_items_search; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_menu_items_search ON public.menu_items USING gin (to_tsvector('simple'::regconfig, (((name)::text || ' '::text) || (COALESCE(description, ''::character varying))::text)));

--
-- Name: idx_menu_items_updated_by; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_menu_items_updated_by ON public.menu_items USING btree (updated_by);

--
-- Name: idx_mii_ingredient; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_mii_ingredient ON public.menu_item_ingredients USING btree (ingredient_id);

--
-- Name: idx_oi_cook_ready; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_oi_cook_ready ON public.order_items USING btree (cook_id, ready_at DESC);

--
-- Name: idx_oi_created_by; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_oi_created_by ON public.order_items USING btree (created_by);

--
-- Name: idx_oi_kitchen_queue; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_oi_kitchen_queue ON public.order_items USING btree (kitchen_status, created_at) WHERE ((kitchen_status)::text = ANY ((ARRAY['QUEUED'::character varying, 'COOKING'::character varying])::text[]));

--
-- Name: idx_oi_menu_item_created; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_oi_menu_item_created ON public.order_items USING btree (menu_item_id, created_at DESC);

--
-- Name: idx_oi_order_status; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_oi_order_status ON public.order_items USING btree (order_id, kitchen_status);

--
-- Name: idx_oi_updated_by; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_oi_updated_by ON public.order_items USING btree (updated_by);

--
-- Name: idx_orders_cashier_ordered; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_orders_cashier_ordered ON public.orders USING btree (cashier_id, ordered_at DESC);

--
-- Name: idx_orders_created_by; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_orders_created_by ON public.orders USING btree (created_by);

--
-- Name: idx_orders_customer_ordered; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_orders_customer_ordered ON public.orders USING btree (customer_id, ordered_at DESC);

--
-- Name: idx_orders_reservation; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_orders_reservation ON public.orders USING btree (reservation_id);

--
-- Name: idx_orders_status_ordered; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_orders_status_ordered ON public.orders USING btree (status, ordered_at DESC);

--
-- Name: idx_orders_table_status; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_orders_table_status ON public.orders USING btree (table_id, status);

--
-- Name: idx_orders_total; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_orders_total ON public.orders USING btree (total_amount);

--
-- Name: idx_orders_type_paystatus_ordered; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_orders_type_paystatus_ordered ON public.orders USING btree (order_type, payment_status, ordered_at DESC);

--
-- Name: idx_orders_unpaid; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_orders_unpaid ON public.orders USING btree (ordered_at DESC) WHERE ((payment_status)::text = 'UNPAID'::text);

--
-- Name: idx_orders_updated_by; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_orders_updated_by ON public.orders USING btree (updated_by);

--
-- Name: idx_payments_created_by; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_payments_created_by ON public.payments USING btree (created_by);

--
-- Name: idx_payments_method_paid; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_payments_method_paid ON public.payments USING btree (method, paid_at DESC);

--
-- Name: idx_payments_order_status; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_payments_order_status ON public.payments USING btree (order_id, status);

--
-- Name: idx_payments_received_by; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_payments_received_by ON public.payments USING btree (received_by, paid_at DESC);

--
-- Name: idx_payments_status_paid; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_payments_status_paid ON public.payments USING btree (status, paid_at DESC);

--
-- Name: idx_payments_updated_by; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_payments_updated_by ON public.payments USING btree (updated_by);

--
-- Name: idx_permissions_created_by; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_permissions_created_by ON public.permissions USING btree (created_by);

--
-- Name: idx_permissions_module; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_permissions_module ON public.permissions USING btree (module);

--
-- Name: idx_permissions_updated_by; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_permissions_updated_by ON public.permissions USING btree (updated_by);

--
-- Name: idx_reservations_created_by; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_reservations_created_by ON public.reservations USING btree (created_by);

--
-- Name: idx_reservations_customer_start; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_reservations_customer_start ON public.reservations USING btree (customer_id, start_time DESC);

--
-- Name: idx_reservations_pending; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_reservations_pending ON public.reservations USING btree (start_time) WHERE ((status)::text = 'PENDING'::text);

--
-- Name: idx_reservations_phone; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_reservations_phone ON public.reservations USING btree (contact_phone);

--
-- Name: idx_reservations_status_start; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_reservations_status_start ON public.reservations USING btree (status, start_time);

--
-- Name: idx_reservations_time_range; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_reservations_time_range ON public.reservations USING btree (start_time, end_time);

--
-- Name: idx_reservations_updated_by; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_reservations_updated_by ON public.reservations USING btree (updated_by);

--
-- Name: idx_reviews_created_by; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_reviews_created_by ON public.reviews USING btree (created_by);

--
-- Name: idx_reviews_rating_created; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_reviews_rating_created ON public.reviews USING btree (rating, created_at DESC);

--
-- Name: idx_reviews_updated_by; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_reviews_updated_by ON public.reviews USING btree (updated_by);

--
-- Name: idx_reviews_visible_created; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_reviews_visible_created ON public.reviews USING btree (is_visible, created_at DESC);

--
-- Name: idx_roles_created_by; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_roles_created_by ON public.roles USING btree (created_by);

--
-- Name: idx_roles_updated_by; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_roles_updated_by ON public.roles USING btree (updated_by);

--
-- Name: idx_rp_granted_by; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_rp_granted_by ON public.role_permissions USING btree (granted_by);

--
-- Name: idx_rp_permission; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_rp_permission ON public.role_permissions USING btree (permission_id);

--
-- Name: idx_rt_table; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_rt_table ON public.reservation_tables USING btree (table_id);

--
-- Name: idx_staff_active_employees; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_staff_active_employees ON public.staff_profiles USING btree (hire_date) WHERE (termination_date IS NULL);

--
-- Name: idx_staff_created_by; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_staff_created_by ON public.staff_profiles USING btree (created_by);

--
-- Name: idx_staff_hire_date; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_staff_hire_date ON public.staff_profiles USING btree (hire_date);

--
-- Name: idx_staff_type_salary; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_staff_type_salary ON public.staff_profiles USING btree (employment_type, monthly_salary);

--
-- Name: idx_staff_updated_by; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_staff_updated_by ON public.staff_profiles USING btree (updated_by);

--
-- Name: idx_suppliers_active; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_suppliers_active ON public.suppliers USING btree (is_active);

--
-- Name: idx_suppliers_created_by; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_suppliers_created_by ON public.suppliers USING btree (created_by);

--
-- Name: idx_suppliers_updated_by; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_suppliers_updated_by ON public.suppliers USING btree (updated_by);

--
-- Name: idx_tables_active_floor; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_tables_active_floor ON public.restaurant_tables USING btree (is_active, floor);

--
-- Name: idx_tables_created_by; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_tables_created_by ON public.restaurant_tables USING btree (created_by);

--
-- Name: idx_tables_status_zone_capacity; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_tables_status_zone_capacity ON public.restaurant_tables USING btree (status, zone, capacity);

--
-- Name: idx_tables_updated_by; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_tables_updated_by ON public.restaurant_tables USING btree (updated_by);

--
-- Name: idx_users_created_by; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_users_created_by ON public.users USING btree (created_by);

--
-- Name: idx_users_full_name; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_users_full_name ON public.users USING btree (lower((full_name)::text));

--
-- Name: idx_users_last_login; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_users_last_login ON public.users USING btree (last_login_at DESC);

--
-- Name: idx_users_role_active_created; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_users_role_active_created ON public.users USING btree (role_id, is_active, created_at DESC);

--
-- Name: idx_users_updated_by; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_users_updated_by ON public.users USING btree (updated_by);

--
-- Name: uq_carts_one_active; Type: INDEX; Schema: public; Owner: -
--

CREATE UNIQUE INDEX uq_carts_one_active ON public.carts USING btree (customer_id) WHERE ((status)::text = 'ACTIVE'::text);

--
-- Name: uq_categories_name; Type: INDEX; Schema: public; Owner: -
--

CREATE UNIQUE INDEX uq_categories_name ON public.categories USING btree (lower((name)::text)) WHERE (deleted_at IS NULL);

--
-- Name: uq_categories_slug; Type: INDEX; Schema: public; Owner: -
--

CREATE UNIQUE INDEX uq_categories_slug ON public.categories USING btree (slug) WHERE (deleted_at IS NULL);

--
-- Name: uq_ingredients_name; Type: INDEX; Schema: public; Owner: -
--

CREATE UNIQUE INDEX uq_ingredients_name ON public.ingredients USING btree (lower((name)::text)) WHERE (deleted_at IS NULL);

--
-- Name: uq_menu_items_sku; Type: INDEX; Schema: public; Owner: -
--

CREATE UNIQUE INDEX uq_menu_items_sku ON public.menu_items USING btree (sku) WHERE (deleted_at IS NULL);

--
-- Name: uq_payments_tx_ref; Type: INDEX; Schema: public; Owner: -
--

CREATE UNIQUE INDEX uq_payments_tx_ref ON public.payments USING btree (transaction_ref) WHERE (transaction_ref IS NOT NULL);

--
-- Name: uq_suppliers_name; Type: INDEX; Schema: public; Owner: -
--

CREATE UNIQUE INDEX uq_suppliers_name ON public.suppliers USING btree (lower((name)::text)) WHERE (deleted_at IS NULL);

--
-- Name: uq_tables_number; Type: INDEX; Schema: public; Owner: -
--

CREATE UNIQUE INDEX uq_tables_number ON public.restaurant_tables USING btree (table_number) WHERE (deleted_at IS NULL);

--
-- Name: uq_users_email; Type: INDEX; Schema: public; Owner: -
--

CREATE UNIQUE INDEX uq_users_email ON public.users USING btree (email) WHERE (deleted_at IS NULL);

--
-- Name: uq_users_phone; Type: INDEX; Schema: public; Owner: -
--

CREATE UNIQUE INDEX uq_users_phone ON public.users USING btree (phone) WHERE ((deleted_at IS NULL) AND (phone IS NOT NULL));

--
-- Name: uq_users_username; Type: INDEX; Schema: public; Owner: -
--

CREATE UNIQUE INDEX uq_users_username ON public.users USING btree (username) WHERE (deleted_at IS NULL);

--
-- Name: v_cart_summary _RETURN; Type: RULE; Schema: public; Owner: -
--

CREATE OR REPLACE VIEW public.v_cart_summary AS
 SELECT c.id AS cart_id,
    c.customer_id,
    c.order_type,
    c.status,
    (count(ci.menu_item_id))::integer AS line_count,
    (COALESCE(sum(ci.quantity), (0)::bigint))::integer AS item_count,
    (COALESCE(sum(((ci.quantity)::numeric * m.price)), (0)::numeric))::numeric(12,2) AS estimated_subtotal,
    (count(*) FILTER (WHERE ((ci.menu_item_id IS NOT NULL) AND (NOT (m.is_active AND m.is_available)))))::integer AS unavailable_lines,
    c.order_id,
    c.created_at,
    c.updated_at AS last_activity_at
   FROM ((public.carts c
     LEFT JOIN public.cart_items ci ON ((ci.cart_id = c.id)))
     LEFT JOIN public.menu_items m ON ((m.id = ci.menu_item_id)))
  GROUP BY c.id;

--
-- Name: cart_items trg_cart_items_before_write; Type: TRIGGER; Schema: public; Owner: -
--

CREATE TRIGGER trg_cart_items_before_write BEFORE INSERT OR DELETE OR UPDATE ON public.cart_items FOR EACH ROW EXECUTE FUNCTION public.fn_cart_items_before_write();

--
-- Name: cart_items trg_cart_items_touch_cart; Type: TRIGGER; Schema: public; Owner: -
--

CREATE TRIGGER trg_cart_items_touch_cart AFTER INSERT OR DELETE OR UPDATE ON public.cart_items FOR EACH ROW EXECUTE FUNCTION public.fn_cart_items_touch_cart();

--
-- Name: cart_items trg_cart_items_updated_at; Type: TRIGGER; Schema: public; Owner: -
--

CREATE TRIGGER trg_cart_items_updated_at BEFORE UPDATE ON public.cart_items FOR EACH ROW EXECUTE FUNCTION public.fn_set_updated_at();

--
-- Name: carts trg_carts_before_write; Type: TRIGGER; Schema: public; Owner: -
--

CREATE TRIGGER trg_carts_before_write BEFORE INSERT OR UPDATE ON public.carts FOR EACH ROW EXECUTE FUNCTION public.fn_carts_before_write();

--
-- Name: carts trg_carts_updated_at; Type: TRIGGER; Schema: public; Owner: -
--

CREATE TRIGGER trg_carts_updated_at BEFORE UPDATE ON public.carts FOR EACH ROW EXECUTE FUNCTION public.fn_set_updated_at();

--
-- Name: categories trg_categories_updated_at; Type: TRIGGER; Schema: public; Owner: -
--

CREATE TRIGGER trg_categories_updated_at BEFORE UPDATE ON public.categories FOR EACH ROW EXECUTE FUNCTION public.fn_set_updated_at();

--
-- Name: customer_profiles trg_customer_profiles_check_role; Type: TRIGGER; Schema: public; Owner: -
--

CREATE TRIGGER trg_customer_profiles_check_role BEFORE INSERT OR UPDATE OF user_id ON public.customer_profiles FOR EACH ROW EXECUTE FUNCTION public.fn_profiles_check_role();

--
-- Name: customer_profiles trg_customer_profiles_updated_at; Type: TRIGGER; Schema: public; Owner: -
--

CREATE TRIGGER trg_customer_profiles_updated_at BEFORE UPDATE ON public.customer_profiles FOR EACH ROW EXECUTE FUNCTION public.fn_set_updated_at();

--
-- Name: ingredients trg_ingredients_check_recipe_units; Type: TRIGGER; Schema: public; Owner: -
--

CREATE TRIGGER trg_ingredients_check_recipe_units BEFORE UPDATE OF unit ON public.ingredients FOR EACH ROW EXECUTE FUNCTION public.fn_ingredients_check_recipe_units();

--
-- Name: ingredients trg_ingredients_updated_at; Type: TRIGGER; Schema: public; Owner: -
--

CREATE TRIGGER trg_ingredients_updated_at BEFORE UPDATE ON public.ingredients FOR EACH ROW EXECUTE FUNCTION public.fn_set_updated_at();

--
-- Name: menu_item_ingredients trg_menu_item_ingredients_check_unit; Type: TRIGGER; Schema: public; Owner: -
--

CREATE TRIGGER trg_menu_item_ingredients_check_unit BEFORE INSERT OR UPDATE OF ingredient_id, quantity_required, unit ON public.menu_item_ingredients FOR EACH ROW EXECUTE FUNCTION public.fn_menu_item_ingredients_check_unit();

--
-- Name: menu_items trg_menu_items_updated_at; Type: TRIGGER; Schema: public; Owner: -
--

CREATE TRIGGER trg_menu_items_updated_at BEFORE UPDATE ON public.menu_items FOR EACH ROW EXECUTE FUNCTION public.fn_set_updated_at();

--
-- Name: order_deliveries trg_order_deliveries_check_type; Type: TRIGGER; Schema: public; Owner: -
--

CREATE TRIGGER trg_order_deliveries_check_type BEFORE INSERT OR UPDATE OF order_id ON public.order_deliveries FOR EACH ROW EXECUTE FUNCTION public.fn_order_deliveries_check_type();

--
-- Name: order_deliveries trg_order_deliveries_updated_at; Type: TRIGGER; Schema: public; Owner: -
--

CREATE TRIGGER trg_order_deliveries_updated_at BEFORE UPDATE ON public.order_deliveries FOR EACH ROW EXECUTE FUNCTION public.fn_set_updated_at();

--
-- Name: order_items trg_order_items_default_price; Type: TRIGGER; Schema: public; Owner: -
--

CREATE TRIGGER trg_order_items_default_price BEFORE INSERT ON public.order_items FOR EACH ROW EXECUTE FUNCTION public.fn_order_items_default_price();

--
-- Name: order_items trg_order_items_refresh_order; Type: TRIGGER; Schema: public; Owner: -
--

CREATE TRIGGER trg_order_items_refresh_order AFTER INSERT OR DELETE OR UPDATE OF order_id, quantity, unit_price, kitchen_status ON public.order_items FOR EACH ROW EXECUTE FUNCTION public.fn_order_items_refresh_order();

--
-- Name: order_items trg_order_items_updated_at; Type: TRIGGER; Schema: public; Owner: -
--

CREATE TRIGGER trg_order_items_updated_at BEFORE UPDATE ON public.order_items FOR EACH ROW EXECUTE FUNCTION public.fn_set_updated_at();

--
-- Name: orders trg_orders_delivery_required; Type: TRIGGER; Schema: public; Owner: -
--

CREATE CONSTRAINT TRIGGER trg_orders_delivery_required AFTER INSERT OR UPDATE OF order_type ON public.orders DEFERRABLE INITIALLY DEFERRED FOR EACH ROW EXECUTE FUNCTION public.fn_orders_delivery_required();

--
-- Name: orders trg_orders_updated_at; Type: TRIGGER; Schema: public; Owner: -
--

CREATE TRIGGER trg_orders_updated_at BEFORE UPDATE ON public.orders FOR EACH ROW EXECUTE FUNCTION public.fn_set_updated_at();

--
-- Name: payments trg_payments_refresh_order; Type: TRIGGER; Schema: public; Owner: -
--

CREATE TRIGGER trg_payments_refresh_order AFTER INSERT OR DELETE OR UPDATE OF order_id, amount, status ON public.payments FOR EACH ROW EXECUTE FUNCTION public.fn_payments_refresh_order();

--
-- Name: payments trg_payments_updated_at; Type: TRIGGER; Schema: public; Owner: -
--

CREATE TRIGGER trg_payments_updated_at BEFORE UPDATE ON public.payments FOR EACH ROW EXECUTE FUNCTION public.fn_set_updated_at();

--
-- Name: permissions trg_permissions_updated_at; Type: TRIGGER; Schema: public; Owner: -
--

CREATE TRIGGER trg_permissions_updated_at BEFORE UPDATE ON public.permissions FOR EACH ROW EXECUTE FUNCTION public.fn_set_updated_at();

--
-- Name: reservation_tables trg_reservation_tables_no_overlap; Type: TRIGGER; Schema: public; Owner: -
--

CREATE TRIGGER trg_reservation_tables_no_overlap BEFORE INSERT OR UPDATE ON public.reservation_tables FOR EACH ROW EXECUTE FUNCTION public.fn_reservation_tables_no_overlap();

--
-- Name: reservations trg_reservations_no_overlap; Type: TRIGGER; Schema: public; Owner: -
--

CREATE TRIGGER trg_reservations_no_overlap BEFORE UPDATE OF start_time, end_time, status ON public.reservations FOR EACH ROW EXECUTE FUNCTION public.fn_reservations_no_overlap();

--
-- Name: reservations trg_reservations_updated_at; Type: TRIGGER; Schema: public; Owner: -
--

CREATE TRIGGER trg_reservations_updated_at BEFORE UPDATE ON public.reservations FOR EACH ROW EXECUTE FUNCTION public.fn_set_updated_at();

--
-- Name: restaurant_tables trg_restaurant_tables_updated_at; Type: TRIGGER; Schema: public; Owner: -
--

CREATE TRIGGER trg_restaurant_tables_updated_at BEFORE UPDATE ON public.restaurant_tables FOR EACH ROW EXECUTE FUNCTION public.fn_set_updated_at();

--
-- Name: reviews trg_reviews_check_order; Type: TRIGGER; Schema: public; Owner: -
--

CREATE TRIGGER trg_reviews_check_order BEFORE INSERT OR UPDATE OF order_item_id ON public.reviews FOR EACH ROW EXECUTE FUNCTION public.fn_reviews_check_order();

--
-- Name: reviews trg_reviews_updated_at; Type: TRIGGER; Schema: public; Owner: -
--

CREATE TRIGGER trg_reviews_updated_at BEFORE UPDATE ON public.reviews FOR EACH ROW EXECUTE FUNCTION public.fn_set_updated_at();

--
-- Name: roles trg_roles_updated_at; Type: TRIGGER; Schema: public; Owner: -
--

CREATE TRIGGER trg_roles_updated_at BEFORE UPDATE ON public.roles FOR EACH ROW EXECUTE FUNCTION public.fn_set_updated_at();

--
-- Name: staff_profiles trg_staff_profiles_check_role; Type: TRIGGER; Schema: public; Owner: -
--

CREATE TRIGGER trg_staff_profiles_check_role BEFORE INSERT OR UPDATE OF user_id ON public.staff_profiles FOR EACH ROW EXECUTE FUNCTION public.fn_profiles_check_role();

--
-- Name: staff_profiles trg_staff_profiles_updated_at; Type: TRIGGER; Schema: public; Owner: -
--

CREATE TRIGGER trg_staff_profiles_updated_at BEFORE UPDATE ON public.staff_profiles FOR EACH ROW EXECUTE FUNCTION public.fn_set_updated_at();

--
-- Name: suppliers trg_suppliers_updated_at; Type: TRIGGER; Schema: public; Owner: -
--

CREATE TRIGGER trg_suppliers_updated_at BEFORE UPDATE ON public.suppliers FOR EACH ROW EXECUTE FUNCTION public.fn_set_updated_at();

--
-- Name: users trg_users_updated_at; Type: TRIGGER; Schema: public; Owner: -
--

CREATE TRIGGER trg_users_updated_at BEFORE UPDATE ON public.users FOR EACH ROW EXECUTE FUNCTION public.fn_set_updated_at();

--
-- Name: refresh_tokens fk1lih5y2npsf8u5o3vhdb9y0os; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.refresh_tokens
    ADD CONSTRAINT fk1lih5y2npsf8u5o3vhdb9y0os FOREIGN KEY (user_id) REFERENCES public.users(id);

--
-- Name: cart_items fk_cart_items_cart; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.cart_items
    ADD CONSTRAINT fk_cart_items_cart FOREIGN KEY (cart_id) REFERENCES public.carts(id) ON UPDATE CASCADE ON DELETE CASCADE;

--
-- Name: cart_items fk_cart_items_menu_item; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.cart_items
    ADD CONSTRAINT fk_cart_items_menu_item FOREIGN KEY (menu_item_id) REFERENCES public.menu_items(id) ON UPDATE CASCADE ON DELETE CASCADE;

--
-- Name: carts fk_carts_created_by; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.carts
    ADD CONSTRAINT fk_carts_created_by FOREIGN KEY (created_by) REFERENCES public.users(id) ON UPDATE CASCADE ON DELETE SET NULL;

--
-- Name: carts fk_carts_customer; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.carts
    ADD CONSTRAINT fk_carts_customer FOREIGN KEY (customer_id) REFERENCES public.users(id) ON UPDATE CASCADE ON DELETE CASCADE;

--
-- Name: carts fk_carts_order; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.carts
    ADD CONSTRAINT fk_carts_order FOREIGN KEY (order_id) REFERENCES public.orders(id) ON UPDATE CASCADE ON DELETE SET NULL;

--
-- Name: carts fk_carts_updated_by; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.carts
    ADD CONSTRAINT fk_carts_updated_by FOREIGN KEY (updated_by) REFERENCES public.users(id) ON UPDATE CASCADE ON DELETE SET NULL;

--
-- Name: categories fk_categories_created_by; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.categories
    ADD CONSTRAINT fk_categories_created_by FOREIGN KEY (created_by) REFERENCES public.users(id) ON UPDATE CASCADE ON DELETE SET NULL;

--
-- Name: categories fk_categories_parent; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.categories
    ADD CONSTRAINT fk_categories_parent FOREIGN KEY (parent_category_id) REFERENCES public.categories(id) ON UPDATE CASCADE ON DELETE SET NULL;

--
-- Name: categories fk_categories_updated_by; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.categories
    ADD CONSTRAINT fk_categories_updated_by FOREIGN KEY (updated_by) REFERENCES public.users(id) ON UPDATE CASCADE ON DELETE SET NULL;

--
-- Name: customer_profiles fk_customer_profiles_created_by; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.customer_profiles
    ADD CONSTRAINT fk_customer_profiles_created_by FOREIGN KEY (created_by) REFERENCES public.users(id) ON UPDATE CASCADE ON DELETE SET NULL;

--
-- Name: customer_profiles fk_customer_profiles_updated_by; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.customer_profiles
    ADD CONSTRAINT fk_customer_profiles_updated_by FOREIGN KEY (updated_by) REFERENCES public.users(id) ON UPDATE CASCADE ON DELETE SET NULL;

--
-- Name: customer_profiles fk_customer_profiles_user; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.customer_profiles
    ADD CONSTRAINT fk_customer_profiles_user FOREIGN KEY (user_id) REFERENCES public.users(id) ON UPDATE CASCADE ON DELETE CASCADE;

--
-- Name: ingredients fk_ingredients_created_by; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.ingredients
    ADD CONSTRAINT fk_ingredients_created_by FOREIGN KEY (created_by) REFERENCES public.users(id) ON UPDATE CASCADE ON DELETE SET NULL;

--
-- Name: ingredients fk_ingredients_supplier; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.ingredients
    ADD CONSTRAINT fk_ingredients_supplier FOREIGN KEY (supplier_id) REFERENCES public.suppliers(id) ON UPDATE CASCADE ON DELETE SET NULL;

--
-- Name: ingredients fk_ingredients_updated_by; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.ingredients
    ADD CONSTRAINT fk_ingredients_updated_by FOREIGN KEY (updated_by) REFERENCES public.users(id) ON UPDATE CASCADE ON DELETE SET NULL;

--
-- Name: inventory_transactions fk_inventory_transactions_order_item; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.inventory_transactions
    ADD CONSTRAINT fk_inventory_transactions_order_item FOREIGN KEY (order_item_id) REFERENCES public.order_items(id) ON UPDATE CASCADE ON DELETE SET NULL;

--
-- Name: menu_items fk_menu_items_category; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.menu_items
    ADD CONSTRAINT fk_menu_items_category FOREIGN KEY (category_id) REFERENCES public.categories(id) ON UPDATE CASCADE ON DELETE RESTRICT;

--
-- Name: menu_items fk_menu_items_created_by; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.menu_items
    ADD CONSTRAINT fk_menu_items_created_by FOREIGN KEY (created_by) REFERENCES public.users(id) ON UPDATE CASCADE ON DELETE SET NULL;

--
-- Name: menu_items fk_menu_items_updated_by; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.menu_items
    ADD CONSTRAINT fk_menu_items_updated_by FOREIGN KEY (updated_by) REFERENCES public.users(id) ON UPDATE CASCADE ON DELETE SET NULL;

--
-- Name: menu_item_ingredients fk_mii_ingredient; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.menu_item_ingredients
    ADD CONSTRAINT fk_mii_ingredient FOREIGN KEY (ingredient_id) REFERENCES public.ingredients(id) ON UPDATE CASCADE ON DELETE RESTRICT;

--
-- Name: menu_item_ingredients fk_mii_menu_item; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.menu_item_ingredients
    ADD CONSTRAINT fk_mii_menu_item FOREIGN KEY (menu_item_id) REFERENCES public.menu_items(id) ON UPDATE CASCADE ON DELETE CASCADE;

--
-- Name: order_deliveries fk_order_deliveries_created_by; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.order_deliveries
    ADD CONSTRAINT fk_order_deliveries_created_by FOREIGN KEY (created_by) REFERENCES public.users(id) ON UPDATE CASCADE ON DELETE SET NULL;

--
-- Name: order_deliveries fk_order_deliveries_order; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.order_deliveries
    ADD CONSTRAINT fk_order_deliveries_order FOREIGN KEY (order_id) REFERENCES public.orders(id) ON UPDATE CASCADE ON DELETE CASCADE;

--
-- Name: order_deliveries fk_order_deliveries_updated_by; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.order_deliveries
    ADD CONSTRAINT fk_order_deliveries_updated_by FOREIGN KEY (updated_by) REFERENCES public.users(id) ON UPDATE CASCADE ON DELETE SET NULL;

--
-- Name: order_items fk_order_items_cook; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.order_items
    ADD CONSTRAINT fk_order_items_cook FOREIGN KEY (cook_id) REFERENCES public.users(id) ON UPDATE CASCADE ON DELETE SET NULL;

--
-- Name: order_items fk_order_items_created_by; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.order_items
    ADD CONSTRAINT fk_order_items_created_by FOREIGN KEY (created_by) REFERENCES public.users(id) ON UPDATE CASCADE ON DELETE SET NULL;

--
-- Name: order_items fk_order_items_menu_item; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.order_items
    ADD CONSTRAINT fk_order_items_menu_item FOREIGN KEY (menu_item_id) REFERENCES public.menu_items(id) ON UPDATE CASCADE ON DELETE RESTRICT;

--
-- Name: order_items fk_order_items_order; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.order_items
    ADD CONSTRAINT fk_order_items_order FOREIGN KEY (order_id) REFERENCES public.orders(id) ON UPDATE CASCADE ON DELETE CASCADE;

--
-- Name: order_items fk_order_items_updated_by; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.order_items
    ADD CONSTRAINT fk_order_items_updated_by FOREIGN KEY (updated_by) REFERENCES public.users(id) ON UPDATE CASCADE ON DELETE SET NULL;

--
-- Name: orders fk_orders_cashier; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.orders
    ADD CONSTRAINT fk_orders_cashier FOREIGN KEY (cashier_id) REFERENCES public.users(id) ON UPDATE CASCADE ON DELETE SET NULL;

--
-- Name: orders fk_orders_created_by; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.orders
    ADD CONSTRAINT fk_orders_created_by FOREIGN KEY (created_by) REFERENCES public.users(id) ON UPDATE CASCADE ON DELETE SET NULL;

--
-- Name: orders fk_orders_customer; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.orders
    ADD CONSTRAINT fk_orders_customer FOREIGN KEY (customer_id) REFERENCES public.users(id) ON UPDATE CASCADE ON DELETE SET NULL;

--
-- Name: orders fk_orders_reservation; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.orders
    ADD CONSTRAINT fk_orders_reservation FOREIGN KEY (reservation_id) REFERENCES public.reservations(id) ON UPDATE CASCADE ON DELETE SET NULL;

--
-- Name: orders fk_orders_table; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.orders
    ADD CONSTRAINT fk_orders_table FOREIGN KEY (table_id) REFERENCES public.restaurant_tables(id) ON UPDATE CASCADE ON DELETE RESTRICT;

--
-- Name: orders fk_orders_updated_by; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.orders
    ADD CONSTRAINT fk_orders_updated_by FOREIGN KEY (updated_by) REFERENCES public.users(id) ON UPDATE CASCADE ON DELETE SET NULL;

--
-- Name: payments fk_payments_created_by; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.payments
    ADD CONSTRAINT fk_payments_created_by FOREIGN KEY (created_by) REFERENCES public.users(id) ON UPDATE CASCADE ON DELETE SET NULL;

--
-- Name: payments fk_payments_order; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.payments
    ADD CONSTRAINT fk_payments_order FOREIGN KEY (order_id) REFERENCES public.orders(id) ON UPDATE CASCADE ON DELETE RESTRICT;

--
-- Name: payments fk_payments_received_by; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.payments
    ADD CONSTRAINT fk_payments_received_by FOREIGN KEY (received_by) REFERENCES public.users(id) ON UPDATE CASCADE ON DELETE SET NULL;

--
-- Name: payments fk_payments_updated_by; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.payments
    ADD CONSTRAINT fk_payments_updated_by FOREIGN KEY (updated_by) REFERENCES public.users(id) ON UPDATE CASCADE ON DELETE SET NULL;

--
-- Name: permissions fk_permissions_created_by; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.permissions
    ADD CONSTRAINT fk_permissions_created_by FOREIGN KEY (created_by) REFERENCES public.users(id) ON UPDATE CASCADE ON DELETE SET NULL;

--
-- Name: permissions fk_permissions_updated_by; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.permissions
    ADD CONSTRAINT fk_permissions_updated_by FOREIGN KEY (updated_by) REFERENCES public.users(id) ON UPDATE CASCADE ON DELETE SET NULL;

--
-- Name: reservations fk_reservations_created_by; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.reservations
    ADD CONSTRAINT fk_reservations_created_by FOREIGN KEY (created_by) REFERENCES public.users(id) ON UPDATE CASCADE ON DELETE SET NULL;

--
-- Name: reservations fk_reservations_customer; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.reservations
    ADD CONSTRAINT fk_reservations_customer FOREIGN KEY (customer_id) REFERENCES public.users(id) ON UPDATE CASCADE ON DELETE SET NULL;

--
-- Name: reservations fk_reservations_updated_by; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.reservations
    ADD CONSTRAINT fk_reservations_updated_by FOREIGN KEY (updated_by) REFERENCES public.users(id) ON UPDATE CASCADE ON DELETE SET NULL;

--
-- Name: restaurant_tables fk_restaurant_tables_created_by; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.restaurant_tables
    ADD CONSTRAINT fk_restaurant_tables_created_by FOREIGN KEY (created_by) REFERENCES public.users(id) ON UPDATE CASCADE ON DELETE SET NULL;

--
-- Name: restaurant_tables fk_restaurant_tables_updated_by; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.restaurant_tables
    ADD CONSTRAINT fk_restaurant_tables_updated_by FOREIGN KEY (updated_by) REFERENCES public.users(id) ON UPDATE CASCADE ON DELETE SET NULL;

--
-- Name: reviews fk_reviews_created_by; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.reviews
    ADD CONSTRAINT fk_reviews_created_by FOREIGN KEY (created_by) REFERENCES public.users(id) ON UPDATE CASCADE ON DELETE SET NULL;

--
-- Name: reviews fk_reviews_order_item; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.reviews
    ADD CONSTRAINT fk_reviews_order_item FOREIGN KEY (order_item_id) REFERENCES public.order_items(id) ON UPDATE CASCADE ON DELETE CASCADE;

--
-- Name: reviews fk_reviews_updated_by; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.reviews
    ADD CONSTRAINT fk_reviews_updated_by FOREIGN KEY (updated_by) REFERENCES public.users(id) ON UPDATE CASCADE ON DELETE SET NULL;

--
-- Name: roles fk_roles_created_by; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.roles
    ADD CONSTRAINT fk_roles_created_by FOREIGN KEY (created_by) REFERENCES public.users(id) ON UPDATE CASCADE ON DELETE SET NULL;

--
-- Name: roles fk_roles_updated_by; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.roles
    ADD CONSTRAINT fk_roles_updated_by FOREIGN KEY (updated_by) REFERENCES public.users(id) ON UPDATE CASCADE ON DELETE SET NULL;

--
-- Name: role_permissions fk_rp_granted_by; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.role_permissions
    ADD CONSTRAINT fk_rp_granted_by FOREIGN KEY (granted_by) REFERENCES public.users(id) ON UPDATE CASCADE ON DELETE SET NULL;

--
-- Name: role_permissions fk_rp_permission; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.role_permissions
    ADD CONSTRAINT fk_rp_permission FOREIGN KEY (permission_id) REFERENCES public.permissions(id) ON UPDATE CASCADE ON DELETE CASCADE;

--
-- Name: role_permissions fk_rp_role; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.role_permissions
    ADD CONSTRAINT fk_rp_role FOREIGN KEY (role_id) REFERENCES public.roles(id) ON UPDATE CASCADE ON DELETE CASCADE;

--
-- Name: reservation_tables fk_rt_reservation; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.reservation_tables
    ADD CONSTRAINT fk_rt_reservation FOREIGN KEY (reservation_id) REFERENCES public.reservations(id) ON UPDATE CASCADE ON DELETE CASCADE;

--
-- Name: reservation_tables fk_rt_table; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.reservation_tables
    ADD CONSTRAINT fk_rt_table FOREIGN KEY (table_id) REFERENCES public.restaurant_tables(id) ON UPDATE CASCADE ON DELETE RESTRICT;

--
-- Name: staff_profiles fk_staff_profiles_created_by; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.staff_profiles
    ADD CONSTRAINT fk_staff_profiles_created_by FOREIGN KEY (created_by) REFERENCES public.users(id) ON UPDATE CASCADE ON DELETE SET NULL;

--
-- Name: staff_profiles fk_staff_profiles_updated_by; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.staff_profiles
    ADD CONSTRAINT fk_staff_profiles_updated_by FOREIGN KEY (updated_by) REFERENCES public.users(id) ON UPDATE CASCADE ON DELETE SET NULL;

--
-- Name: staff_profiles fk_staff_profiles_user; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.staff_profiles
    ADD CONSTRAINT fk_staff_profiles_user FOREIGN KEY (user_id) REFERENCES public.users(id) ON UPDATE CASCADE ON DELETE CASCADE;

--
-- Name: suppliers fk_suppliers_created_by; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.suppliers
    ADD CONSTRAINT fk_suppliers_created_by FOREIGN KEY (created_by) REFERENCES public.users(id) ON UPDATE CASCADE ON DELETE SET NULL;

--
-- Name: suppliers fk_suppliers_updated_by; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.suppliers
    ADD CONSTRAINT fk_suppliers_updated_by FOREIGN KEY (updated_by) REFERENCES public.users(id) ON UPDATE CASCADE ON DELETE SET NULL;

--
-- Name: users fk_users_created_by; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.users
    ADD CONSTRAINT fk_users_created_by FOREIGN KEY (created_by) REFERENCES public.users(id) ON UPDATE CASCADE ON DELETE SET NULL;

--
-- Name: users fk_users_role; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.users
    ADD CONSTRAINT fk_users_role FOREIGN KEY (role_id) REFERENCES public.roles(id) ON UPDATE CASCADE ON DELETE RESTRICT;

--
-- Name: users fk_users_updated_by; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.users
    ADD CONSTRAINT fk_users_updated_by FOREIGN KEY (updated_by) REFERENCES public.users(id) ON UPDATE CASCADE ON DELETE SET NULL;

--
