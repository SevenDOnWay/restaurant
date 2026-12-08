-- =====================================================================
-- Migration: stock is deducted when an order is placed
-- File     : database/migrations/2026-12-08_stock_at_order_placement.sql
-- Branch   : feat/stock-guard
--
-- What it changes
--   1. Stock and movement quantities keep 3 decimals (numeric(14,3)), so a
--      5 g recipe line on a kg ingredient (0.005 kg) is no longer rounded away.
--   2. inventory_transactions gets a RETURN movement type (stock given back
--      when an order is cancelled) and an order_item_id link, so a cancel
--      returns exactly what that item used.
--   3. fn_unit_factor(from, to) is the one place recipe units convert to
--      stock units (g<->kg, ml<->l, same unit = 1). Anything else is NULL.
--   4. Triggers stop recipe lines whose unit cannot convert to the
--      ingredient's unit, or whose amount is below 0.001 stock units, and
--      stop an ingredient's unit from changing to one its recipes cannot use.
--
-- How to run (Neon console → SQL editor)
--   a. Run the CHECK query below on its own first. It must return no rows;
--      if it does, fix those recipe lines, then continue.
--   b. Run everything from BEGIN to COMMIT in one go. It is all-or-nothing.
--
-- Note on orders already open when you deploy: their items were placed before
-- stock was deducted at placement, so they use no stock now and cancelling
-- them returns nothing (there is no USAGE row to reverse). Only orders placed
-- after the deploy move stock.
-- =====================================================================


-- ---------------------------------------------------------------------
-- a. CHECK FIRST (read-only): recipe lines that the new rules would reject
-- ---------------------------------------------------------------------
-- SELECT mii.menu_item_id, m.name AS dish, i.id AS ingredient_id, i.name AS ingredient,
--        mii.quantity_required, mii.unit AS recipe_unit, i.unit AS stock_unit
--   FROM menu_item_ingredients mii
--   JOIN ingredients i ON i.id = mii.ingredient_id
--   JOIN menu_items m  ON m.id = mii.menu_item_id
--  WHERE NOT (mii.unit = i.unit
--             OR (mii.unit, i.unit) IN (('g','kg'), ('kg','g'), ('ml','l'), ('l','ml')))
--     OR mii.quantity_required * CASE WHEN mii.unit = i.unit THEN 1
--                                     WHEN mii.unit IN ('g','ml') THEN 0.001
--                                     ELSE 1000 END < 0.001;


BEGIN;

-- ---------------------------------------------------------------------
-- 1. Three decimals for stock and movements
-- ---------------------------------------------------------------------
ALTER TABLE public.ingredients
    ALTER COLUMN stock_quantity TYPE numeric(14,3),
    ALTER COLUMN reorder_level  TYPE numeric(14,3);

ALTER TABLE public.inventory_transactions
    ALTER COLUMN quantity_after  TYPE numeric(14,3),
    ALTER COLUMN quantity_change TYPE numeric(14,3);


-- ---------------------------------------------------------------------
-- 2. RETURN movements, linked to the order item they belong to
-- ---------------------------------------------------------------------
ALTER TABLE public.inventory_transactions DROP CONSTRAINT inventory_transactions_type_check;
ALTER TABLE public.inventory_transactions
    ADD CONSTRAINT inventory_transactions_type_check CHECK (((type)::text = ANY ((ARRAY[
        'INITIAL'::character varying, 'RESTOCK'::character varying, 'WASTE'::character varying,
        'ADJUSTMENT'::character varying, 'USAGE'::character varying, 'RETURN'::character varying
    ])::text[])));

ALTER TABLE public.inventory_transactions ADD COLUMN order_item_id bigint;
COMMENT ON COLUMN public.inventory_transactions.order_item_id IS
    'Order item a USAGE (placed) or RETURN (cancelled) movement belongs to. NULL for manual movements.';

ALTER TABLE ONLY public.inventory_transactions
    ADD CONSTRAINT fk_inventory_transactions_order_item FOREIGN KEY (order_item_id)
        REFERENCES public.order_items(id) ON UPDATE CASCADE ON DELETE SET NULL;

CREATE INDEX idx_inventory_transactions_order_item
    ON public.inventory_transactions USING btree (order_item_id) WHERE (order_item_id IS NOT NULL);


-- ---------------------------------------------------------------------
-- 3. Unit conversion: recipe unit -> stock unit
-- ---------------------------------------------------------------------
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

COMMENT ON FUNCTION public.fn_unit_factor(character varying, character varying) IS
    'Multiply a recipe quantity in p_from by this to get p_to. NULL when the units cannot convert.';


-- ---------------------------------------------------------------------
-- 4. Guards on recipe lines and ingredient units
-- ---------------------------------------------------------------------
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

CREATE TRIGGER trg_menu_item_ingredients_check_unit
    BEFORE INSERT OR UPDATE OF ingredient_id, quantity_required, unit ON public.menu_item_ingredients
    FOR EACH ROW EXECUTE FUNCTION public.fn_menu_item_ingredients_check_unit();

CREATE TRIGGER trg_ingredients_check_recipe_units
    BEFORE UPDATE OF unit ON public.ingredients
    FOR EACH ROW EXECUTE FUNCTION public.fn_ingredients_check_recipe_units();


-- Existing recipe lines are not re-checked by the triggers above, so fail the
-- whole migration here if any of them break the new rules (see the CHECK query).
DO $$
DECLARE
    v_bad TEXT;
BEGIN
    SELECT string_agg(m.name || ' / ' || i.name || ' (' || mii.unit || ' -> ' || i.unit || ')', '; ')
      INTO v_bad
      FROM menu_item_ingredients mii
      JOIN ingredients i ON i.id = mii.ingredient_id
      JOIN menu_items m  ON m.id = mii.menu_item_id
     WHERE fn_unit_factor(mii.unit, i.unit) IS NULL
        OR mii.quantity_required * fn_unit_factor(mii.unit, i.unit) < 0.001;
    IF v_bad IS NOT NULL THEN
        RAISE EXCEPTION 'Fix these recipe lines first: %', v_bad;
    END IF;
END;
$$;

COMMIT;
