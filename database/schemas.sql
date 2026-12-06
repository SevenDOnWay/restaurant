-- =====================================================================
-- Restaurant Management System — Shopping Cart Schema
-- File   : database/schemas.sql
-- Target : PostgreSQL 15+
--
-- Features:
--   1. carts       — one ACTIVE cart per customer (TAKEAWAY or DELIVERY)
--   2. cart_items  — junction carts M:N menu_items (quantity, note)
--   3. indexes     — unique active cart, customer history, updated_at
--   4. triggers    — active customer check, freeze checked out carts, dish checks
--   5. functions   — fn_checkout_cart() atomic checkout into orders & order_items
--                    fn_abandon_stale_carts() clean up inactive carts
--   6. view        — v_cart_summary (cart badge and summary with menu prices)
-- =====================================================================

BEGIN;

ALTER TABLE menu_items ADD COLUMN IF NOT EXISTS advance_order_hours SMALLINT NOT NULL DEFAULT 0;

DROP VIEW     IF EXISTS v_cart_summary;
DROP FUNCTION IF EXISTS fn_checkout_cart(BIGINT, VARCHAR, VARCHAR, VARCHAR) CASCADE;
DROP FUNCTION IF EXISTS fn_abandon_stale_carts(INTEGER)                     CASCADE;
DROP TABLE    IF EXISTS cart_items, carts CASCADE;
DROP FUNCTION IF EXISTS fn_carts_before_write()      CASCADE;
DROP FUNCTION IF EXISTS fn_cart_items_before_write() CASCADE;
DROP FUNCTION IF EXISTS fn_cart_items_touch_cart()   CASCADE;

-- =====================================================================
-- 1. carts
-- =====================================================================
CREATE TABLE carts (
    id              BIGINT GENERATED ALWAYS AS IDENTITY,
    customer_id     BIGINT       NOT NULL,
    order_type      VARCHAR(10)  NOT NULL DEFAULT 'DELIVERY',
    status          VARCHAR(12)  NOT NULL DEFAULT 'ACTIVE',
    note            VARCHAR(500),                 -- copied to orders.note at checkout
    order_id        BIGINT,                       -- the order this cart became
    checked_out_at  TIMESTAMPTZ,
    created_at      TIMESTAMPTZ  NOT NULL DEFAULT now(),
    updated_at      TIMESTAMPTZ  NOT NULL DEFAULT now(),   -- also bumped when items change (= last activity)
    created_by      BIGINT,
    updated_by      BIGINT,

    CONSTRAINT pk_carts PRIMARY KEY (id),
    CONSTRAINT uq_carts_order UNIQUE (order_id),            -- one cart → at most one order
    CONSTRAINT fk_carts_customer FOREIGN KEY (customer_id) REFERENCES users (id)
        ON DELETE CASCADE ON UPDATE CASCADE,      -- a cart is temporary data of its owner
    CONSTRAINT fk_carts_order FOREIGN KEY (order_id) REFERENCES orders (id)
        ON DELETE SET NULL ON UPDATE CASCADE,     -- cart history survives if the order is purged
    CONSTRAINT fk_carts_created_by FOREIGN KEY (created_by) REFERENCES users (id)
        ON DELETE SET NULL ON UPDATE CASCADE,
    CONSTRAINT fk_carts_updated_by FOREIGN KEY (updated_by) REFERENCES users (id)
        ON DELETE SET NULL ON UPDATE CASCADE,
    CONSTRAINT chk_carts_order_type   CHECK (order_type IN ('TAKEAWAY', 'DELIVERY')),
    CONSTRAINT chk_carts_status       CHECK (status IN ('ACTIVE', 'CHECKED_OUT', 'ABANDONED')),
    CONSTRAINT chk_carts_checked_out  CHECK ((status = 'CHECKED_OUT') = (checked_out_at IS NOT NULL)),
    CONSTRAINT chk_carts_order_link   CHECK (order_id IS NULL OR status = 'CHECKED_OUT'),
    CONSTRAINT chk_carts_checkout_time CHECK (checked_out_at IS NULL OR checked_out_at >= created_at)
);

-- =====================================================================
-- 2. cart_items  (JUNCTION: carts M:N menu_items)
--    One row per dish; adding the same dish again increases quantity.
-- =====================================================================
CREATE TABLE cart_items (
    cart_id       BIGINT       NOT NULL,
    menu_item_id  BIGINT       NOT NULL,
    quantity      SMALLINT     NOT NULL DEFAULT 1,
    note          VARCHAR(300),                   -- "no onions", copied to order_items.note
    added_at      TIMESTAMPTZ  NOT NULL DEFAULT now(),
    updated_at    TIMESTAMPTZ  NOT NULL DEFAULT now(),

    CONSTRAINT pk_cart_items PRIMARY KEY (cart_id, menu_item_id),
    CONSTRAINT fk_cart_items_cart FOREIGN KEY (cart_id) REFERENCES carts (id)
        ON DELETE CASCADE ON UPDATE CASCADE,      -- lines belong to the cart
    CONSTRAINT fk_cart_items_menu_item FOREIGN KEY (menu_item_id) REFERENCES menu_items (id)
        ON DELETE CASCADE ON UPDATE CASCADE,      -- a cart line is disposable; dishes are soft-deleted anyway
    CONSTRAINT chk_cart_items_quantity CHECK (quantity BETWEEN 1 AND 100)
);

-- =====================================================================
-- 3. INDEXES
-- =====================================================================
CREATE UNIQUE INDEX uq_carts_one_active ON carts (customer_id) WHERE status = 'ACTIVE';  -- "my cart" + one active cart per customer
CREATE INDEX idx_carts_customer_created  ON carts (customer_id, created_at DESC);         -- cart history (covers FK)
CREATE INDEX idx_carts_status_updated    ON carts (status, updated_at);                   -- abandoned-cart clean-up / report
CREATE INDEX idx_carts_created_by        ON carts (created_by);
CREATE INDEX idx_carts_updated_by        ON carts (updated_by);
CREATE INDEX idx_cart_items_menu_item    ON cart_items (menu_item_id);                    -- "how many carts hold this dish" (PK covers cart_id)

-- =====================================================================
-- 4. TRIGGERS
-- =====================================================================
CREATE TRIGGER trg_carts_updated_at      BEFORE UPDATE ON carts      FOR EACH ROW EXECUTE FUNCTION fn_set_updated_at();
CREATE TRIGGER trg_cart_items_updated_at BEFORE UPDATE ON cart_items FOR EACH ROW EXECUTE FUNCTION fn_set_updated_at();

-- 4.1 carts: owner must be an active customer; a finished cart is frozen
CREATE FUNCTION fn_carts_before_write() RETURNS TRIGGER LANGUAGE plpgsql AS $$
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

CREATE TRIGGER trg_carts_before_write
    BEFORE INSERT OR UPDATE ON carts
    FOR EACH ROW EXECUTE FUNCTION fn_carts_before_write();

-- 4.2 cart_items: only ACTIVE carts change; only dishes you can order now
CREATE FUNCTION fn_cart_items_before_write() RETURNS TRIGGER LANGUAGE plpgsql AS $$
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

CREATE TRIGGER trg_cart_items_before_write
    BEFORE INSERT OR UPDATE OR DELETE ON cart_items
    FOR EACH ROW EXECUTE FUNCTION fn_cart_items_before_write();

-- 4.3 any change to the items counts as activity on the cart
CREATE FUNCTION fn_cart_items_touch_cart() RETURNS TRIGGER LANGUAGE plpgsql AS $$
BEGIN
    UPDATE carts SET updated_at = now()
     WHERE id = coalesce(NEW.cart_id, OLD.cart_id) AND status = 'ACTIVE';
    RETURN NULL;
END;
$$;

CREATE TRIGGER trg_cart_items_touch_cart
    AFTER INSERT OR UPDATE OR DELETE ON cart_items
    FOR EACH ROW EXECUTE FUNCTION fn_cart_items_touch_cart();

-- =====================================================================
-- 5. FUNCTIONS
-- =====================================================================

-- 5.1 CHECKOUT — cart → order, all or nothing.
--   Returns the new orders.id.
--   For DELIVERY, missing recipient details fall back to the customer's
--   account (full_name, phone) and profile (default_address).
-- ---------------------------------------------------------------------
CREATE FUNCTION fn_checkout_cart(
    p_cart_id          BIGINT,
    p_recipient_name   VARCHAR DEFAULT NULL,
    p_recipient_phone  VARCHAR DEFAULT NULL,
    p_delivery_address VARCHAR DEFAULT NULL
) RETURNS BIGINT LANGUAGE plpgsql AS $$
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
    -- lock the cart so a double click cannot check it out twice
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

    -- dishes that were removed or sold out since they were added
    SELECT string_agg('"' || m.name || '"', ', ' ORDER BY m.name) INTO v_blocked
      FROM cart_items ci JOIN menu_items m ON m.id = ci.menu_item_id
     WHERE ci.cart_id = p_cart_id AND NOT (m.is_active AND m.is_available);
    IF v_blocked IS NOT NULL THEN
        RAISE EXCEPTION 'Not available any more: % — remove them from the cart first', v_blocked
              USING ERRCODE = 'check_violation';
    END IF;

    -- delivery details (form values, else account/profile defaults)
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

    -- next order code for today (restaurant local date): ORD-YYYYMMDD-NNNN
    v_prefix := 'ORD-' || to_char(now() AT TIME ZONE 'Asia/Ho_Chi_Minh', 'YYYYMMDD') || '-';
    PERFORM pg_advisory_xact_lock(hashtext(v_prefix));          -- two checkouts never get the same number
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

    -- unit_price = today's menu price (trigger), line_total generated, subtotal by trigger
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

-- 5.2 mark carts with no activity for p_days days as ABANDONED
--     (call from a scheduled job, e.g. Spring @Scheduled once a night)
-- ---------------------------------------------------------------------
CREATE FUNCTION fn_abandon_stale_carts(p_days INTEGER DEFAULT 7) RETURNS INTEGER LANGUAGE plpgsql AS $$
DECLARE
    v_count INTEGER;
BEGIN
    UPDATE carts SET status = 'ABANDONED'
     WHERE status = 'ACTIVE' AND updated_at < now() - make_interval(days => p_days);
    GET DIAGNOSTICS v_count = ROW_COUNT;
    RETURN v_count;
END;
$$;

-- =====================================================================
-- 6. VIEW — cart page / mini-cart badge (prices are today's menu prices)
-- =====================================================================
CREATE VIEW v_cart_summary AS
SELECT c.id                                                         AS cart_id,
       c.customer_id,
       c.order_type,
       c.status,
       count(ci.menu_item_id)::int                                  AS line_count,
       coalesce(sum(ci.quantity), 0)::int                           AS item_count,
       coalesce(sum(ci.quantity * m.price), 0)::NUMERIC(12,2)       AS estimated_subtotal,
       count(*) FILTER (WHERE ci.menu_item_id IS NOT NULL
                          AND NOT (m.is_active AND m.is_available))::int AS unavailable_lines,
       c.order_id,
       c.created_at,
       c.updated_at                                                 AS last_activity_at
  FROM carts c
  LEFT JOIN cart_items ci ON ci.cart_id = c.id
  LEFT JOIN menu_items m  ON m.id = ci.menu_item_id
 GROUP BY c.id;

-- =====================================================================
-- 7. COMMENTS
-- =====================================================================
COMMENT ON TABLE  carts                 IS 'Online shopping cart of a customer (TAKEAWAY or DELIVERY). One ACTIVE cart per customer.';
COMMENT ON TABLE  cart_items            IS 'Junction table: carts M:N menu_items, with quantity. No price: frozen only at checkout.';
COMMENT ON COLUMN carts.order_id        IS 'Order created from this cart by fn_checkout_cart().';
COMMENT ON COLUMN carts.updated_at      IS 'Last activity: also bumped when cart items change. Used to abandon stale carts.';
COMMENT ON FUNCTION fn_checkout_cart(BIGINT, VARCHAR, VARCHAR, VARCHAR)
                                        IS 'Turns an ACTIVE cart into a PENDING order (+ delivery details) in one transaction. Returns orders.id.';
COMMENT ON FUNCTION fn_abandon_stale_carts(INTEGER)
                                        IS 'Marks ACTIVE carts without activity for N days as ABANDONED. Returns the number of carts.';
COMMENT ON VIEW   v_cart_summary        IS 'Per cart: lines, items, estimated subtotal at current menu prices, unavailable lines.';

COMMIT;
