-- =====================================================================
-- Restaurant Management System — seed / demo data
-- File   : database/seed-data.sql
-- Requires database/schema.sql to be loaded first (into an empty schema).
--
-- refresh_tokens is intentionally left empty (session data, not seed data).
-- User triggers (updated_at, order total refresh, delivery checks …) are
-- disabled while loading so the rows are restored exactly as dumped.
--
-- Regenerate:
--   pg_dump "$DATABASE_URL" --data-only --schema=public \
--     --exclude-table-data=public.refresh_tokens --no-owner --no-privileges \
--     --column-inserts --rows-per-insert=50
-- =====================================================================

BEGIN;

ALTER TABLE public.roles DISABLE TRIGGER USER;
ALTER TABLE public.users DISABLE TRIGGER USER;
ALTER TABLE public.reservations DISABLE TRIGGER USER;
ALTER TABLE public.restaurant_tables DISABLE TRIGGER USER;
ALTER TABLE public.orders DISABLE TRIGGER USER;
ALTER TABLE public.carts DISABLE TRIGGER USER;
ALTER TABLE public.categories DISABLE TRIGGER USER;
ALTER TABLE public.menu_items DISABLE TRIGGER USER;
ALTER TABLE public.cart_items DISABLE TRIGGER USER;
ALTER TABLE public.customer_profiles DISABLE TRIGGER USER;
ALTER TABLE public.suppliers DISABLE TRIGGER USER;
ALTER TABLE public.ingredients DISABLE TRIGGER USER;
ALTER TABLE public.inventory_transactions DISABLE TRIGGER USER;
ALTER TABLE public.menu_item_ingredients DISABLE TRIGGER USER;
ALTER TABLE public.order_deliveries DISABLE TRIGGER USER;
ALTER TABLE public.order_items DISABLE TRIGGER USER;
ALTER TABLE public.payments DISABLE TRIGGER USER;
ALTER TABLE public.permissions DISABLE TRIGGER USER;
ALTER TABLE public.reservation_tables DISABLE TRIGGER USER;
ALTER TABLE public.reviews DISABLE TRIGGER USER;
ALTER TABLE public.role_permissions DISABLE TRIGGER USER;
ALTER TABLE public.staff_profiles DISABLE TRIGGER USER;

SET statement_timeout = 0;
SET lock_timeout = 0;
SET idle_in_transaction_session_timeout = 0;
SET transaction_timeout = 0;
SET client_encoding = 'UTF8';
SET standard_conforming_strings = on;
SELECT pg_catalog.set_config('search_path', '', false);
SET check_function_bodies = false;
SET xmloption = content;
SET client_min_messages = warning;
SET row_security = off;

--
-- Data for Name: roles; Type: TABLE DATA; Schema: public; Owner: -
--

INSERT INTO public.roles (id, name, display_name, description, is_staff, is_active, created_at, updated_at, created_by, updated_by) OVERRIDING SYSTEM VALUE VALUES
	(1, 'ADMIN', 'Administrator', 'Full system access: users, roles, settings, reports', true, true, '2024-01-15 02:00:00+00', '2024-01-15 02:00:00+00', NULL, NULL),
	(2, 'MANAGER', 'Manager', 'Runs the restaurant: menu, stock, tables, staff, reports', true, true, '2024-01-15 02:00:00+00', '2024-01-15 02:00:00+00', NULL, NULL),
	(3, 'CASHIER', 'Cashier', 'Front of house: takes orders and payments', true, true, '2024-01-15 02:00:00+00', '2024-01-15 02:00:00+00', NULL, NULL),
	(4, 'COOK', 'Cook', 'Kitchen: works the order queue', true, true, '2024-01-15 02:00:00+00', '2024-01-15 02:00:00+00', NULL, NULL),
	(5, 'CUSTOMER', 'Customer', 'Guest with an online account', false, true, '2024-01-15 02:00:00+00', '2024-01-15 02:00:00+00', NULL, NULL);

--
-- Data for Name: users; Type: TABLE DATA; Schema: public; Owner: -
--

INSERT INTO public.users (id, role_id, username, email, password_hash, full_name, phone, avatar_url, last_login_at, is_active, deleted_at, created_at, updated_at, created_by, updated_by) OVERRIDING SYSTEM VALUE VALUES
	(1, 1, 'admin', 'admin@restaurant.com', '$2a$10$NIzsoZO3DbDSaS75ZzlkeehBF84WrPAbXAVUq0/DuNpyUlYR2b3.C', 'Nguyễn Văn An', '0903111222', NULL, '2026-11-07 01:02:00+00', true, NULL, '2024-01-15 02:00:00+00', '2024-01-15 02:00:00+00', NULL, NULL),
	(3, 3, 'cashier', 'cashier@restaurant.com', '$2a$10$X5.uQD8/UBPEYpsZ4zZ7H.XoPO2I.IebQnxYxmL.urqHIKSOqJ3ei', 'Lê Hoàng Long', '0903333444', NULL, '2026-11-07 09:55:00+00', true, NULL, '2025-03-10 03:00:00+00', '2025-03-10 03:00:00+00', 1, 1),
	(4, 4, 'cook', 'cook@restaurant.com', '$2a$10$h3yEn6kfhbczCkXxFWUG4.oyXpW8erl6gIGMUwkJRDzzlqLAUswFK', 'Phạm Văn Minh', '0903444555', NULL, '2026-11-07 08:30:00+00', true, NULL, '2024-01-20 00:00:00+00', '2024-01-20 00:00:00+00', 1, 1),
	(5, 4, 'cook.tuan', 'tuan.nguyen@restaurant.com', '$2a$10$q69J9SZaGO11gVdlfWab6eKhfMDNMaS.1Q36PDNdNKEKh8krBvSYK', 'Nguyễn Anh Tuấn', '0903666777', NULL, '2026-11-07 09:00:00+00', true, NULL, '2025-08-01 00:00:00+00', '2025-08-01 00:00:00+00', 2, 2),
	(6, 3, 'cashier.mai', 'mai.vo@restaurant.com', '$2a$10$uU7XHWOGXDmfqgnqXoikje4GXgEWkh9JbZIjsaIXTLlY6Izz5IXWG', 'Võ Ngọc Mai', '0903777888', NULL, '2026-11-07 10:02:00+00', true, NULL, '2025-09-15 03:00:00+00', '2025-09-15 03:00:00+00', 2, 2),
	(7, 5, 'customer', 'customer@restaurant.com', '$2a$10$1EV3iB0jBhjhg3V8Q3kkfOxVgDaDIAeKACEcEiUL831ulpon4/Es6', 'Phạm Thị Dung', '0912555666', '/img/avatars/dung.jpg', '2026-11-07 03:20:00+00', true, NULL, '2026-03-02 13:11:00+00', '2026-03-02 13:11:00+00', NULL, NULL),
	(8, 5, 'khanh.do', 'khanh.do@gmail.com', '$2a$10$7cgPMUK81fTRP2dAP353NeSSaxYmLieGqq23dda0Q0b.28YmiCtWy', 'Đỗ Quốc Khánh', '0938123456', NULL, '2026-11-06 10:30:00+00', true, NULL, '2026-05-11 05:40:00+00', '2026-05-11 05:40:00+00', NULL, NULL),
	(9, 5, 'linh.bui', 'linh.bui@gmail.com', '$2a$10$G4RDtMcJr/2QAvhn47TNROWiGxyKSRAS0Fj347J7TRk3KFZn8qBf2', 'Bùi Thùy Linh', '0938234567', NULL, '2026-11-07 02:05:00+00', true, NULL, '2026-06-20 11:22:00+00', '2026-06-20 11:22:00+00', NULL, NULL),
	(10, 5, 'son.dang', 'son.dang@yahoo.com', '$2a$10$L0rI.X6dCvNZyHFiHRickeAR9yJCCbr/znVI3PvbG/k9IOnB0u7T6', 'Đặng Hải Sơn', '0938345678', NULL, '2026-11-07 12:40:00+00', true, NULL, '2026-08-02 04:05:00+00', '2026-08-02 04:05:00+00', NULL, NULL),
	(11, 5, 'testuser_1794638867481', 'testuser_1794638867481@test.com', '$2a$10$RISE60ozqEncxZKcgYAmaeP66r/dVriRTcTyFntC4ART7Lhxrd9um', 'Test User', NULL, NULL, NULL, true, NULL, '2026-11-14 06:47:48.36436+00', '2026-11-14 06:47:48.463905+00', NULL, NULL),
	(12, 5, 'testuser_1794639786651', 'testuser_1794639786651@restaurant.com', '$2a$10$OEtwywjK3OTZK3Pe4how6uKEsgGbrz7VY3wkDknsTBamZj2ufTUsa', 'Nguyễn Văn A', NULL, NULL, NULL, true, NULL, '2026-11-14 07:03:07.638513+00', '2026-11-14 07:03:07.853239+00', NULL, NULL),
	(13, 5, 'ab_6651', 'ab_6651@restaurant.com', '$2a$10$37P9sKF1s5RMYJb2uZwAx.mpMiNPkW2ehKdPJWWK5AzILuC6WRxQa', 'Trần B', NULL, NULL, NULL, true, NULL, '2026-11-14 07:03:08.19796+00', '2026-11-14 07:03:08.365189+00', NULL, NULL),
	(14, 5, 'ngodaloc2006', 'ngodaloc2006@gmail.com', '$2a$10$5gDkEOUfLYCbbrNUzmj0s.M9XE1Fn6.vOWuwJ95Mz5x9.UXge7HJi', 'ngo', NULL, NULL, NULL, true, NULL, '2026-11-14 14:36:56.653922+00', '2026-11-14 14:36:56.854438+00', NULL, NULL),
	(15, 5, 'abcdef', 'abcdef@gmail.com', '$2a$10$q/W4ErwkypgtiXMh5JUFCeERPlvKr32f5xgqHbdkEq0LJLWeRvK6K', 'Nguyễn Tiến Thành', NULL, NULL, NULL, true, NULL, '2026-11-14 16:27:44.991058+00', '2026-11-14 16:27:46.190552+00', NULL, NULL),
	(2, 2, 'manager', 'manager@restaurant.com', '$2a$10$tevGVyRXYITYipY6cSuJlu9exVWDQDz5KaxuUa9fECvYtd1BqCdzC', 'Trần Thị Bích', '0903222333', '/img/avatars/manager.jpg', '2026-11-07 02:15:00+00', true, NULL, '2024-02-01 01:30:00+00', '2026-12-06 08:09:56.289401+00', 1, 1),
	(16, 1, 'abc', 'abc@gmail.com', '$2a$10$T7HRhRbbKnotqnRdQ5FbmuoBunNu54Kq6/Pv8fP9sQCffX.URWBIe', 'abc', NULL, NULL, NULL, true, NULL, '2026-11-29 13:28:50.380682+00', '2026-12-06 12:52:38.439941+00', NULL, NULL);

--
-- Data for Name: reservations; Type: TABLE DATA; Schema: public; Owner: -
--

INSERT INTO public.reservations (id, reservation_code, customer_id, contact_name, contact_phone, party_size, start_time, end_time, status, special_request, deposit_amount, cancelled_at, cancel_reason, created_at, updated_at, created_by, updated_by) OVERRIDING SYSTEM VALUE VALUES
	(1, 'RSV-20261018-0001', 7, 'Phạm Thị Dung', '0912555666', 2, '2026-10-20 05:00:00+00', '2026-10-20 06:30:00+00', 'COMPLETED', NULL, 0.00, NULL, NULL, '2026-10-18 14:10:00+00', '2026-10-18 14:10:00+00', 7, 7),
	(2, 'RSV-20261021-0001', 8, 'Đỗ Quốc Khánh', '0938123456', 4, '2026-10-22 12:00:00+00', '2026-10-22 14:00:00+00', 'COMPLETED', 'High chair for a toddler', 0.00, NULL, NULL, '2026-10-21 08:45:00+00', '2026-10-21 08:45:00+00', 8, 8),
	(3, 'RSV-20261026-0001', NULL, 'Hoàng Minh Đức', '0977456789', 6, '2026-10-27 11:30:00+00', '2026-10-27 13:30:00+00', 'NO_SHOW', NULL, 0.00, NULL, NULL, '2026-10-26 03:02:00+00', '2026-10-26 03:02:00+00', 3, 3),
	(4, 'RSV-20261029-0001', 9, 'Bùi Thùy Linh', '0938234567', 2, '2026-10-30 12:00:00+00', '2026-10-30 13:30:00+00', 'CANCELLED', NULL, 0.00, '2026-10-30 03:12:00+00', 'Change of plans, will rebook next week', '2026-10-29 01:30:00+00', '2026-10-29 01:30:00+00', 9, 9),
	(5, 'RSV-20261101-0001', 7, 'Phạm Thị Dung', '0912555666', 8, '2026-11-03 11:00:00+00', '2026-11-03 13:30:00+00', 'COMPLETED', 'Company dinner, need a projector', 500000.00, NULL, NULL, '2026-11-01 02:20:00+00', '2026-11-01 02:20:00+00', 7, 7),
	(6, 'RSV-20261105-0001', 10, 'Đặng Hải Sơn', '0938345678', 3, '2026-11-07 13:00:00+00', '2026-11-07 14:30:00+00', 'SEATED', NULL, 0.00, NULL, NULL, '2026-11-05 06:00:00+00', '2026-11-05 06:00:00+00', 10, 10),
	(7, 'RSV-20261106-0001', 8, 'Đỗ Quốc Khánh', '0938123456', 10, '2026-11-08 11:30:00+00', '2026-11-08 14:00:00+00', 'CONFIRMED', 'Family reunion, please join two tables', 300000.00, NULL, NULL, '2026-11-06 10:30:00+00', '2026-11-06 10:30:00+00', 8, 8),
	(8, 'RSV-20261106-0002', NULL, 'Võ Thị Hồng', '0966567890', 4, '2026-11-08 12:00:00+00', '2026-11-08 13:30:00+00', 'CONFIRMED', NULL, 0.00, NULL, NULL, '2026-11-06 04:15:00+00', '2026-11-06 04:15:00+00', 6, 6),
	(9, 'RSV-20261107-0001', 9, 'Bùi Thùy Linh', '0938234567', 2, '2026-11-09 05:00:00+00', '2026-11-09 06:00:00+00', 'PENDING', NULL, 0.00, NULL, NULL, '2026-11-07 02:05:00+00', '2026-11-07 02:05:00+00', 9, 9),
	(10, 'RSV-20261107-0002', 7, 'Nguyễn Văn Tài', '0909888777', 4, '2026-11-14 12:00:00+00', '2026-11-14 14:00:00+00', 'PENDING', 'Birthday dinner for my father — candle on the dessert', 0.00, NULL, NULL, '2026-11-07 03:20:00+00', '2026-11-07 03:20:00+00', 7, 7),
	(13, 'RSV-20261115-0001', 14, 'seven', '089898989', 2, '2026-11-15 12:00:00+00', '2026-11-15 14:00:00+00', 'CONFIRMED', NULL, 0.00, NULL, NULL, '2026-11-14 14:37:08.473736+00', '2026-11-14 14:37:08.473736+00', 14, 14),
	(18, 'RSV-20261115-0002', 15, 'Nguyễn Tiến Thành', '0458794569', 2, '2026-11-15 04:00:00+00', '2026-11-15 06:00:00+00', 'SEATED', NULL, 0.00, NULL, NULL, '2026-11-14 16:30:24.391213+00', '2026-11-27 16:38:10.594569+00', 15, 15);

--
-- Data for Name: restaurant_tables; Type: TABLE DATA; Schema: public; Owner: -
--

INSERT INTO public.restaurant_tables (id, table_number, capacity, zone, floor, status, has_power_outlet, is_wheelchair_accessible, note, is_active, deleted_at, created_at, updated_at, created_by, updated_by) OVERRIDING SYSTEM VALUE VALUES
	(2, 'T02', 2, 'INDOOR', 1, 'OCCUPIED', true, true, NULL, true, NULL, '2024-01-16 07:00:00+00', '2024-01-16 07:00:00+00', 2, 2),
	(5, 'T05', 4, 'INDOOR', 1, 'OCCUPIED', true, false, 'Near the open kitchen', true, NULL, '2024-01-16 07:00:00+00', '2024-01-16 07:00:00+00', 2, 2),
	(6, 'T06', 6, 'INDOOR', 1, 'AVAILABLE', false, false, 'Can be joined with T07', true, NULL, '2024-01-16 07:00:00+00', '2024-01-16 07:00:00+00', 2, 2),
	(9, 'T09', 4, 'OUTDOOR', 1, 'AVAILABLE', false, true, 'Garden patio, no smoking', true, NULL, '2024-01-16 07:00:00+00', '2024-01-16 07:00:00+00', 2, 2),
	(1, 'T01', 2, 'INDOOR', 1, 'AVAILABLE', true, true, 'Window seat for two', true, NULL, '2024-01-16 07:00:00+00', '2026-12-06 13:21:11.581791+00', 2, 2),
	(8, 'T08', 8, 'VIP', 2, 'AVAILABLE', true, false, 'Private room with karaoke screen', true, NULL, '2024-01-16 07:00:00+00', '2026-12-01 04:13:53.545571+00', 2, 2),
	(4, 'T04', 4, 'INDOOR', 1, 'AVAILABLE', false, true, NULL, true, NULL, '2024-01-16 07:00:00+00', '2026-12-04 14:03:01.246939+00', 2, 2),
	(3, 'T03', 4, 'INDOOR', 1, 'OCCUPIED', false, true, NULL, true, NULL, '2024-01-16 07:00:00+00', '2026-12-06 06:02:58.950942+00', 2, 2),
	(7, 'T07', 6, 'INDOOR', 1, 'OCCUPIED', false, false, 'Can be joined with T06', true, NULL, '2024-01-16 07:00:00+00', '2026-12-06 07:26:47.378722+00', 2, 2);

--
-- Data for Name: orders; Type: TABLE DATA; Schema: public; Owner: -
--

INSERT INTO public.orders (id, order_code, order_type, status, payment_status, customer_id, cashier_id, table_id, reservation_id, guest_count, subtotal, tax_rate, discount_amount, note, ordered_at, completed_at, cancelled_at, cancel_reason, created_at, updated_at, created_by, updated_by) OVERRIDING SYSTEM VALUE VALUES
	(20, 'ORD-20261206-0001', 'DINE_IN', 'PENDING', 'UNPAID', NULL, NULL, 3, NULL, 1, 185000.00, 0.0800, 0.00, NULL, '2026-12-06 06:02:58.950942+00', NULL, NULL, NULL, '2026-12-06 06:02:58.950942+00', '2026-12-06 06:02:58.950942+00', 1, 1),
	(21, 'ORD-20261206-0002', 'DINE_IN', 'PENDING', 'UNPAID', NULL, NULL, 7, NULL, 1, 470000.00, 0.0800, 0.00, NULL, '2026-12-06 07:26:47.378722+00', NULL, NULL, NULL, '2026-12-06 07:26:47.378722+00', '2026-12-06 07:26:47.378722+00', 1, 1),
	(8, 'ORD-20261106-0001', 'TAKEAWAY', 'CANCELLED', 'UNPAID', 8, 3, NULL, NULL, NULL, 0.00, 0.0800, 0.00, NULL, '2026-11-06 10:45:00+00', NULL, '2026-11-06 10:52:00+00', 'Customer cancelled: waiting time too long', '2026-11-06 10:45:00+00', '2026-11-07 16:35:21.730011+00', 3, 3),
	(9, 'ORD-20261107-0001', 'DINE_IN', 'SERVED', 'UNPAID', 10, 3, 5, 6, 3, 405000.00, 0.0800, 0.00, NULL, '2026-11-07 13:05:00+00', NULL, NULL, NULL, '2026-11-07 13:05:00+00', '2026-11-07 16:35:21.730011+00', 3, 3),
	(17, 'ORD-20261129-0001', 'DELIVERY', 'READY', 'UNPAID', 16, NULL, NULL, NULL, NULL, 130000.00, 0.0800, 0.00, 'me m beo', '2026-11-29 14:03:16.521894+00', NULL, NULL, NULL, '2026-11-29 14:03:16.521894+00', '2026-11-29 14:55:53.080877+00', 16, 1),
	(10, 'ORD-20261107-0002', 'DINE_IN', 'PREPARING', 'UNPAID', NULL, 6, 2, NULL, 2, 235000.00, 0.0800, 0.00, 'Walk-in guests', '2026-11-07 14:05:00+00', NULL, NULL, NULL, '2026-11-07 14:05:00+00', '2026-11-07 16:35:21.730011+00', 6, 6),
	(1, 'ORD-20261020-0001', 'DINE_IN', 'COMPLETED', 'PAID', 7, 3, 3, 1, 2, 235000.00, 0.0800, 0.00, NULL, '2026-10-20 05:10:00+00', '2026-10-20 06:05:00+00', NULL, NULL, '2026-10-20 05:10:00+00', '2026-11-07 16:35:21.730011+00', 3, 3),
	(2, 'ORD-20261022-0001', 'DINE_IN', 'COMPLETED', 'PAID', 8, 3, 6, 2, 4, 365000.00, 0.0800, 0.00, NULL, '2026-10-22 12:10:00+00', '2026-10-22 13:40:00+00', NULL, NULL, '2026-10-22 12:10:00+00', '2026-11-07 16:35:21.730011+00', 3, 3),
	(3, 'ORD-20261025-0001', 'TAKEAWAY', 'COMPLETED', 'PAID', 9, 6, NULL, NULL, NULL, 150000.00, 0.0800, 0.00, 'Extra pickles please', '2026-10-25 04:40:00+00', '2026-10-25 05:00:00+00', NULL, NULL, '2026-10-25 04:40:00+00', '2026-11-07 16:35:21.730011+00', 6, 6),
	(4, 'ORD-20261028-0001', 'DINE_IN', 'COMPLETED', 'PAID', NULL, 6, 1, NULL, 1, 95000.00, 0.0800, 0.00, NULL, '2026-10-28 06:10:00+00', '2026-10-28 06:45:00+00', NULL, NULL, '2026-10-28 06:10:00+00', '2026-11-07 16:35:21.730011+00', 6, 6),
	(5, 'ORD-20261101-0001', 'DELIVERY', 'COMPLETED', 'PAID', 10, 3, NULL, NULL, NULL, 230000.00, 0.0800, 10000.00, 'Loyalty voucher -10k', '2026-11-01 11:30:00+00', '2026-11-01 12:15:00+00', NULL, NULL, '2026-11-01 11:30:00+00', '2026-11-07 16:35:21.730011+00', 3, 3),
	(6, 'ORD-20261103-0001', 'DINE_IN', 'COMPLETED', 'PAID', 7, 3, 8, 5, 8, 1060000.00, 0.0800, 50000.00, 'Company dinner; 500k deposit already paid', '2026-11-03 11:05:00+00', '2026-11-03 13:20:00+00', NULL, NULL, '2026-11-03 11:05:00+00', '2026-11-07 16:35:21.730011+00', 3, 3),
	(7, 'ORD-20261105-0001', 'DINE_IN', 'COMPLETED', 'PAID', 9, 6, 4, NULL, 2, 205000.00, 0.0800, 0.00, NULL, '2026-11-05 05:20:00+00', '2026-11-05 06:00:00+00', NULL, NULL, '2026-11-05 05:20:00+00', '2026-11-07 16:35:21.730011+00', 6, 6);

--
-- Data for Name: carts; Type: TABLE DATA; Schema: public; Owner: -
--

INSERT INTO public.carts (id, customer_id, order_type, status, note, order_id, checked_out_at, created_at, updated_at, created_by, updated_by) OVERRIDING SYSTEM VALUE VALUES
	(10, 16, 'DELIVERY', 'CHECKED_OUT', 'me m beo', 17, '2026-11-29 14:03:16.777496+00', '2026-11-29 14:02:42.224145+00', '2026-11-29 14:03:16.521894+00', 16, 16);

--
-- Data for Name: categories; Type: TABLE DATA; Schema: public; Owner: -
--

INSERT INTO public.categories (id, name, slug, description, parent_category_id, display_order, image_url, is_active, deleted_at, created_at, updated_at, created_by, updated_by) OVERRIDING SYSTEM VALUE VALUES
	(1, 'Appetizers', 'appetizers', 'Spring rolls and small plates to share', NULL, 1, '/img/categories/appetizers.jpg', true, NULL, '2024-01-16 03:00:00+00', '2024-01-16 03:00:00+00', 2, 2),
	(2, 'Noodle Soups', 'noodle-soups', 'Phở, bún and other hot noodle bowls', NULL, 2, '/img/categories/noodles.jpg', true, NULL, '2024-01-16 03:00:00+00', '2024-01-16 03:00:00+00', 2, 2),
	(3, 'Rice Dishes', 'rice-dishes', 'Broken rice plates and rice combos', NULL, 3, '/img/categories/rice.jpg', true, NULL, '2024-01-16 03:00:00+00', '2024-01-16 03:00:00+00', 2, 2),
	(4, 'Grilled Specialties', 'grilled', 'Charcoal-grilled meats', NULL, 4, '/img/categories/grilled.jpg', true, NULL, '2024-01-16 03:00:00+00', '2024-01-16 03:00:00+00', 2, 2),
	(5, 'Desserts', 'desserts', 'Traditional Vietnamese sweets', NULL, 5, '/img/categories/desserts.jpg', true, NULL, '2024-01-16 03:00:00+00', '2024-01-16 03:00:00+00', 2, 2),
	(6, 'Drinks', 'drinks', 'Coffee, juices and teas', NULL, 6, '/img/categories/drinks.jpg', true, NULL, '2024-01-16 03:00:00+00', '2024-01-16 03:00:00+00', 2, 2),
	(7, 'Coffee', 'coffee', 'Vietnamese phin-filtered coffee', 6, 1, NULL, true, NULL, '2024-01-16 03:05:00+00', '2024-01-16 03:05:00+00', 2, 2),
	(8, 'Juices & Teas', 'juices-teas', 'Fresh juices and iced teas', 6, 2, NULL, true, NULL, '2024-01-16 03:05:00+00', '2024-01-16 03:05:00+00', 2, 2);

--
-- Data for Name: menu_items; Type: TABLE DATA; Schema: public; Owner: -
--

INSERT INTO public.menu_items (id, sku, name, description, category_id, price, cost_price, preparation_time_minutes, calories, is_vegetarian, is_spicy, spice_level, is_available, image_url, is_active, deleted_at, created_at, updated_at, created_by, updated_by, advance_order_hours) OVERRIDING SYSTEM VALUE VALUES
	(1, 'APP-001', 'Gỏi Cuốn Tôm Thịt', 'Fresh rice-paper rolls with shrimp, pork, herbs and peanut hoisin dip', 1, 45000.00, 16000.00, 8, 280, false, false, 0, true, '/img/menu/app-001.jpg', true, NULL, '2024-01-16 04:00:00+00', '2024-01-16 04:00:00+00', 2, 2, 0),
	(2, 'APP-002', 'Chả Giò', 'Crispy fried pork & shrimp spring rolls with fish-sauce dip', 1, 50000.00, 18000.00, 12, 420, false, false, 0, true, '/img/menu/app-002.jpg', true, NULL, '2024-01-16 04:00:00+00', '2024-01-16 04:00:00+00', 2, 2, 0),
	(3, 'NDL-001', 'Phở Bò Tái Nạm', 'Hanoi-style beef noodle soup with rare steak and brisket', 2, 65000.00, 26000.00, 10, 550, false, false, 0, true, '/img/menu/ndl-001.jpg', true, NULL, '2024-01-16 04:00:00+00', '2024-01-16 04:00:00+00', 2, 2, 0),
	(4, 'NDL-002', 'Bún Bò Huế', 'Spicy lemongrass beef noodle soup from Huế', 2, 70000.00, 28000.00, 12, 620, false, true, 3, true, '/img/menu/ndl-002.jpg', true, NULL, '2024-01-16 04:00:00+00', '2024-01-16 04:00:00+00', 2, 2, 0),
	(5, 'RIC-001', 'Cơm Tấm Sườn Nướng', 'Broken rice with grilled pork chop, pickles and scallion oil', 3, 60000.00, 24000.00, 15, 750, false, false, 0, true, '/img/menu/ric-001.jpg', true, NULL, '2024-01-16 04:00:00+00', '2024-01-16 04:00:00+00', 2, 2, 0),
	(6, 'RIC-002', 'Đậu Hũ Sốt Cà Chua', 'Fried tofu in tomato sauce served with steamed broken rice', 3, 45000.00, 14000.00, 12, 480, true, false, 0, true, '/img/menu/ric-002.jpg', true, NULL, '2024-01-16 04:00:00+00', '2024-01-16 04:00:00+00', 2, 2, 0),
	(7, 'GRL-001', 'Bún Chả Hà Nội', 'Charcoal-grilled pork patties and belly with vermicelli and herbs', 4, 60000.00, 23000.00, 15, 680, false, false, 0, true, '/img/menu/grl-001.jpg', true, NULL, '2024-01-16 04:00:00+00', '2024-01-16 04:00:00+00', 2, 2, 0),
	(8, 'DES-001', 'Chè Ba Màu', 'Three-colour dessert: mung bean, red bean, pandan jelly, coconut milk', 5, 30000.00, 9000.00, 5, 350, true, false, 0, true, '/img/menu/des-001.jpg', true, NULL, '2024-01-16 04:00:00+00', '2024-01-16 04:00:00+00', 2, 2, 0),
	(9, 'DRK-001', 'Cà Phê Sữa Đá', 'Robusta phin coffee with condensed milk over ice', 7, 30000.00, 8000.00, 5, 180, true, false, 0, true, '/img/menu/drk-001.jpg', true, NULL, '2024-01-16 04:00:00+00', '2024-01-16 04:00:00+00', 2, 2, 0),
	(10, 'DRK-002', 'Nước Mía Tắc', 'Fresh-pressed sugarcane juice with kumquat', 8, 25000.00, 7000.00, 4, 160, true, false, 0, true, '/img/menu/drk-002.jpg', true, NULL, '2024-01-16 04:00:00+00', '2024-01-16 04:00:00+00', 2, 2, 0);

--
-- Data for Name: cart_items; Type: TABLE DATA; Schema: public; Owner: -
--

INSERT INTO public.cart_items (cart_id, menu_item_id, quantity, note, added_at, updated_at) VALUES
	(10, 4, 1, NULL, '2026-11-29 14:02:42.369757+00', '2026-11-29 14:02:42.369757+00'),
	(10, 9, 2, NULL, '2026-11-29 14:02:44.522432+00', '2026-11-29 14:02:48.871188+00');

--
-- Data for Name: customer_profiles; Type: TABLE DATA; Schema: public; Owner: -
--

INSERT INTO public.customer_profiles (user_id, date_of_birth, default_address, loyalty_points, dietary_note, marketing_opt_in, created_at, updated_at, created_by, updated_by) VALUES
	(7, '1995-02-14', '150 Cách Mạng Tháng 8, Quận 10, TP.HCM', 260, NULL, true, '2026-03-02 13:11:00+00', '2026-03-02 13:11:00+00', 7, 7),
	(8, NULL, '7 Điện Biên Phủ, Bình Thạnh, TP.HCM', 70, 'Has a toddler, needs high chair', false, '2026-05-11 05:40:00+00', '2026-05-11 05:40:00+00', 8, 8),
	(9, '1998-10-01', NULL, 40, 'Prefers vegetarian dishes', true, '2026-06-20 11:22:00+00', '2026-06-20 11:22:00+00', 9, 9),
	(10, NULL, '201 Nguyễn Thị Minh Khai, Quận 3, TP.HCM', 30, 'Loves spicy food', false, '2026-08-02 04:05:00+00', '2026-08-02 04:05:00+00', 10, 10),
	(12, NULL, NULL, 0, NULL, false, '2026-11-14 07:03:07.611269+00', '2026-11-14 07:03:07.611269+00', 12, 12),
	(13, NULL, NULL, 0, NULL, false, '2026-11-14 07:03:08.188738+00', '2026-11-14 07:03:08.188738+00', 13, 13),
	(14, NULL, NULL, 0, NULL, false, '2026-11-14 14:36:57.699694+00', '2026-11-14 14:36:57.699694+00', 14, 14),
	(15, NULL, NULL, 0, NULL, false, '2026-11-14 16:27:44.792306+00', '2026-11-14 16:27:44.792306+00', 15, 15),
	(16, NULL, NULL, 0, NULL, false, '2026-11-29 13:28:51.480219+00', '2026-11-29 13:28:51.480219+00', 16, 16);

--
-- Data for Name: delivery_order_items; Type: TABLE DATA; Schema: public; Owner: -

--
-- Data for Name: delivery_orders; Type: TABLE DATA; Schema: public; Owner: -

--
-- Data for Name: suppliers; Type: TABLE DATA; Schema: public; Owner: -
--

INSERT INTO public.suppliers (id, name, contact_person, phone, email, address, is_active, deleted_at, created_at, updated_at, created_by, updated_by) OVERRIDING SYSTEM VALUE VALUES
	(1, 'Vissan Meat Co.', 'Mr. Hùng', '02838554433', 'sales@vissan.example.vn', '420 Nơ Trang Long, Bình Thạnh, TP.HCM', true, NULL, '2024-01-16 02:00:00+00', '2024-01-16 02:00:00+00', 2, 2),
	(2, 'Cà Mau Seafood', 'Ms. Ngọc', '02903667788', 'order@camauseafood.example.vn', 'Khu CN Hòa Trung, Cà Mau', true, NULL, '2024-01-16 02:00:00+00', '2024-01-16 02:00:00+00', 2, 2),
	(3, 'Bánh Phở Hà Nội', 'Mr. Tâm', '0909112233', NULL, '15 Hậu Giang, Quận 6, TP.HCM', true, NULL, '2024-01-16 02:00:00+00', '2024-01-16 02:00:00+00', 2, 2),
	(4, 'Trảng Bàng Rice Paper', 'Ms. Sáu', '02763881122', NULL, 'Trảng Bàng, Tây Ninh', true, NULL, '2024-01-16 02:00:00+00', '2024-01-16 02:00:00+00', 2, 2),
	(5, 'Phú Quốc Fish Sauce', 'Mr. Lộc', '02973845566', 'contact@pqfishsauce.example.vn', 'Dương Đông, Phú Quốc', true, NULL, '2024-01-16 02:00:00+00', '2024-01-16 02:00:00+00', 2, 2),
	(6, 'Đà Lạt Farm', 'Ms. Thảo', '02633822244', 'farm@dalat.example.vn', 'Phường 7, Đà Lạt, Lâm Đồng', true, NULL, '2024-01-16 02:00:00+00', '2024-01-16 02:00:00+00', 2, 2),
	(7, 'Mekong Rice Co.', 'Mr. Phúc', '02923771155', 'sales@mekongrice.example.vn', 'Ninh Kiều, Cần Thơ', true, NULL, '2024-01-16 02:00:00+00', '2024-01-16 02:00:00+00', 2, 2),
	(8, 'Đậu Hũ Bà Ba', 'Ms. Ba', '0918223344', NULL, '88 Bình Tiên, Quận 6, TP.HCM', true, NULL, '2024-01-16 02:00:00+00', '2024-01-16 02:00:00+00', 2, 2),
	(9, 'Trung Nguyên', 'Mr. Đạt', '02838223399', 'b2b@trungnguyen.example.vn', '82-84 Bùi Thị Xuân, Quận 1, TP.HCM', true, NULL, '2024-01-16 02:00:00+00', '2024-01-16 02:00:00+00', 2, 2),
	(10, 'Vinamilk', 'Ms. Yến', '02854155555', 'horeca@vinamilk.example.vn', '10 Tân Trào, Quận 7, TP.HCM', true, NULL, '2024-01-16 02:00:00+00', '2024-01-16 02:00:00+00', 2, 2);

--
-- Data for Name: ingredients; Type: TABLE DATA; Schema: public; Owner: -
--

INSERT INTO public.ingredients (id, name, unit, stock_quantity, reorder_level, cost_per_unit, supplier_id, last_restocked_at, is_active, deleted_at, created_at, updated_at, created_by, updated_by, category, sku) OVERRIDING SYSTEM VALUE VALUES
	(2, 'Pork shoulder', 'kg', 15.00, 6.00, 140000.00, 1, '2026-11-05 23:30:00+00', true, NULL, '2024-01-16 05:00:00+00', '2024-01-16 05:00:00+00', 2, 2, NULL, NULL),
	(4, 'Fresh rice noodles', 'kg', 20.00, 8.00, 25000.00, 3, '2026-11-06 22:45:00+00', true, NULL, '2024-01-16 05:00:00+00', '2024-01-16 05:00:00+00', 2, 2, NULL, NULL),
	(5, 'Rice paper', 'pcs', 400.00, 100.00, 500.00, 4, '2026-10-28 02:00:00+00', true, NULL, '2024-01-16 05:00:00+00', '2024-01-16 05:00:00+00', 2, 2, NULL, NULL),
	(6, 'Fish sauce', 'l', 18.00, 5.00, 60000.00, 5, '2026-10-15 03:00:00+00', true, NULL, '2024-01-16 05:00:00+00', '2024-01-16 05:00:00+00', 2, 2, NULL, NULL),
	(7, 'Fresh herbs', 'bunch', 30.00, 10.00, 8000.00, 6, '2026-11-06 22:45:00+00', true, NULL, '2024-01-16 05:00:00+00', '2024-01-16 05:00:00+00', 2, 2, NULL, NULL),
	(8, 'Broken rice', 'kg', 25.00, 10.00, 22000.00, 7, '2026-11-01 01:00:00+00', true, NULL, '2024-01-16 05:00:00+00', '2024-01-16 05:00:00+00', 2, 2, NULL, NULL),
	(9, 'Firm tofu', 'kg', 8.00, 3.00, 35000.00, 8, '2026-11-05 23:30:00+00', true, NULL, '2024-01-16 05:00:00+00', '2024-01-16 05:00:00+00', 2, 2, NULL, NULL),
	(10, 'Robusta coffee', 'kg', 4.00, 2.00, 220000.00, 9, '2026-10-25 02:30:00+00', true, NULL, '2024-01-16 05:00:00+00', '2024-01-16 05:00:00+00', 2, 2, NULL, NULL),
	(11, 'Condensed milk', 'l', 1.50, 2.00, 55000.00, 10, '2026-10-20 02:30:00+00', true, NULL, '2024-01-16 05:00:00+00', '2024-01-16 05:00:00+00', 2, 2, NULL, NULL),
	(12, 'Sugarcane', 'kg', 30.00, 10.00, 12000.00, 6, '2026-11-06 22:45:00+00', true, NULL, '2024-01-16 05:00:00+00', '2024-01-16 05:00:00+00', 2, 2, NULL, NULL),
	(1, 'Beef sirloin', 'kg', 45.50, 5.00, 280000.00, 1, '2026-12-06 08:26:30.181759+00', true, NULL, '2024-01-16 05:00:00+00', '2026-12-06 08:26:30.771593+00', 2, NULL, NULL, NULL),
	(3, 'Tiger shrimp', 'kg', 27.80, 3.00, 320000.00, 2, '2026-12-06 12:37:11.835808+00', true, NULL, '2024-01-16 05:00:00+00', '2026-12-06 12:37:22.262782+00', 2, NULL, NULL, NULL);

--
-- Data for Name: inventory_transactions; Type: TABLE DATA; Schema: public; Owner: -
--

INSERT INTO public.inventory_transactions (id, created_at, created_by, note, quantity_after, quantity_change, type, ingredient_id) VALUES
	(1, '2026-12-06 07:56:53.381242+00', NULL, 'Quick restock', 35.00, 1.50, 'RESTOCK', 1),
	(2, '2026-12-06 08:00:24.767856+00', NULL, 'Quick restock', 36.50, 1.50, 'RESTOCK', 1),
	(3, '2026-12-06 08:01:15.091235+00', NULL, 'Quick restock', 38.00, 1.50, 'RESTOCK', 1),
	(4, '2026-12-06 08:02:39.534171+00', NULL, 'Quick restock', 39.50, 1.50, 'RESTOCK', 1),
	(5, '2026-12-06 08:06:20.977789+00', NULL, 'Quick restock', 41.00, 1.50, 'RESTOCK', 1),
	(6, '2026-12-06 08:16:55.286572+00', NULL, 'Quick restock', 42.50, 1.50, 'RESTOCK', 1),
	(7, '2026-12-06 08:24:34.10855+00', NULL, 'Quick restock', 44.00, 1.50, 'RESTOCK', 1),
	(8, '2026-12-06 08:26:30.181759+00', NULL, 'Quick restock', 45.50, 1.50, 'RESTOCK', 1),
	(9, '2026-12-06 12:37:11.836806+00', NULL, 'Quick restock', 27.80, 25.00, 'RESTOCK', 3);

--
-- Data for Name: menu_item_ingredients; Type: TABLE DATA; Schema: public; Owner: -
--

INSERT INTO public.menu_item_ingredients (menu_item_id, ingredient_id, quantity_required, unit, is_optional, created_at) VALUES
	(1, 3, 60.000, 'g', false, '2024-01-16 05:30:00+00'),
	(1, 2, 40.000, 'g', false, '2024-01-16 05:30:00+00'),
	(1, 5, 2.000, 'pcs', false, '2024-01-16 05:30:00+00'),
	(1, 4, 50.000, 'g', false, '2024-01-16 05:30:00+00'),
	(1, 7, 0.300, 'bunch', false, '2024-01-16 05:30:00+00'),
	(2, 2, 80.000, 'g', false, '2024-01-16 05:30:00+00'),
	(2, 3, 30.000, 'g', false, '2024-01-16 05:30:00+00'),
	(2, 5, 3.000, 'pcs', false, '2024-01-16 05:30:00+00'),
	(2, 6, 10.000, 'ml', false, '2024-01-16 05:30:00+00'),
	(3, 1, 150.000, 'g', false, '2024-01-16 05:30:00+00'),
	(3, 4, 200.000, 'g', false, '2024-01-16 05:30:00+00'),
	(3, 6, 15.000, 'ml', false, '2024-01-16 05:30:00+00'),
	(3, 7, 0.500, 'bunch', true, '2024-01-16 05:30:00+00'),
	(4, 1, 120.000, 'g', false, '2024-01-16 05:30:00+00'),
	(4, 4, 200.000, 'g', false, '2024-01-16 05:30:00+00'),
	(4, 6, 20.000, 'ml', false, '2024-01-16 05:30:00+00'),
	(5, 2, 180.000, 'g', false, '2024-01-16 05:30:00+00'),
	(5, 8, 250.000, 'g', false, '2024-01-16 05:30:00+00'),
	(5, 6, 20.000, 'ml', false, '2024-01-16 05:30:00+00'),
	(6, 9, 250.000, 'g', false, '2024-01-16 05:30:00+00'),
	(6, 8, 200.000, 'g', false, '2024-01-16 05:30:00+00'),
	(7, 2, 200.000, 'g', false, '2024-01-16 05:30:00+00'),
	(7, 4, 150.000, 'g', false, '2024-01-16 05:30:00+00'),
	(7, 6, 30.000, 'ml', false, '2024-01-16 05:30:00+00'),
	(8, 11, 30.000, 'ml', true, '2024-01-16 05:30:00+00'),
	(9, 10, 25.000, 'g', false, '2024-01-16 05:30:00+00'),
	(9, 11, 30.000, 'ml', false, '2024-01-16 05:30:00+00'),
	(10, 12, 400.000, 'g', false, '2024-01-16 05:30:00+00');

--
-- Data for Name: order_deliveries; Type: TABLE DATA; Schema: public; Owner: -
--

INSERT INTO public.order_deliveries (order_id, recipient_name, recipient_phone, delivery_address, shipper_name, estimated_delivery_at, delivered_at, created_at, updated_at, created_by, updated_by) VALUES
	(5, 'Đặng Hải Sơn', '0938345678', '201 Nguyễn Thị Minh Khai, Quận 3, TP.HCM', 'Grab — Trần Văn Kiên', '2026-11-01 12:10:00+00', '2026-11-01 12:12:00+00', '2026-11-01 11:30:00+00', '2026-11-01 11:30:00+00', 3, 3),
	(17, 'abc', '0888888888', 'meo m be', NULL, NULL, NULL, '2026-11-29 14:03:16.521894+00', '2026-11-29 14:03:16.521894+00', 16, 16);

--
-- Data for Name: order_items; Type: TABLE DATA; Schema: public; Owner: -
--

INSERT INTO public.order_items (id, order_id, menu_item_id, quantity, unit_price, kitchen_status, cook_id, note, started_at, ready_at, created_at, updated_at, created_by, updated_by) OVERRIDING SYSTEM VALUE VALUES
	(1, 1, 3, 2, 65000.00, 'SERVED', 4, NULL, '2026-10-20 05:12:00+00', '2026-10-20 05:22:00+00', '2026-10-20 05:10:00+00', '2026-10-20 05:10:00+00', 3, 3),
	(2, 1, 1, 1, 45000.00, 'SERVED', 5, NULL, '2026-10-20 05:11:00+00', '2026-10-20 05:18:00+00', '2026-10-20 05:10:00+00', '2026-10-20 05:10:00+00', 3, 3),
	(3, 1, 9, 2, 30000.00, 'SERVED', 5, 'Less sugar', '2026-10-20 05:11:00+00', '2026-10-20 05:15:00+00', '2026-10-20 05:10:00+00', '2026-10-20 05:10:00+00', 3, 3),
	(4, 2, 7, 2, 60000.00, 'SERVED', 4, NULL, '2026-10-22 12:13:00+00', '2026-10-22 12:28:00+00', '2026-10-22 12:10:00+00', '2026-10-22 12:10:00+00', 3, 3),
	(5, 2, 2, 2, 50000.00, 'SERVED', 5, NULL, '2026-10-22 12:12:00+00', '2026-10-22 12:24:00+00', '2026-10-22 12:10:00+00', '2026-10-22 12:10:00+00', 3, 3),
	(6, 2, 4, 1, 70000.00, 'SERVED', 4, 'Medium spicy', '2026-10-22 12:14:00+00', '2026-10-22 12:26:00+00', '2026-10-22 12:10:00+00', '2026-10-22 12:10:00+00', 3, 3),
	(7, 2, 10, 3, 25000.00, 'SERVED', 5, NULL, '2026-10-22 12:11:00+00', '2026-10-22 12:15:00+00', '2026-10-22 12:10:00+00', '2026-10-22 12:10:00+00', 3, 3),
	(8, 3, 5, 2, 60000.00, 'SERVED', 4, 'Extra pickles', '2026-10-25 04:41:00+00', '2026-10-25 04:55:00+00', '2026-10-25 04:40:00+00', '2026-10-25 04:40:00+00', 6, 6),
	(9, 3, 9, 1, 30000.00, 'SERVED', 5, NULL, '2026-10-25 04:41:00+00', '2026-10-25 04:45:00+00', '2026-10-25 04:40:00+00', '2026-10-25 04:40:00+00', 6, 6),
	(10, 4, 3, 1, 65000.00, 'SERVED', 4, NULL, '2026-10-28 06:11:00+00', '2026-10-28 06:20:00+00', '2026-10-28 06:10:00+00', '2026-10-28 06:10:00+00', 6, 6),
	(11, 4, 8, 1, 30000.00, 'SERVED', 5, NULL, '2026-10-28 06:30:00+00', '2026-10-28 06:34:00+00', '2026-10-28 06:10:00+00', '2026-10-28 06:10:00+00', 6, 6),
	(12, 5, 4, 2, 70000.00, 'SERVED', 4, 'Broth packed separately', '2026-11-01 11:32:00+00', '2026-11-01 11:45:00+00', '2026-11-01 11:30:00+00', '2026-11-01 11:30:00+00', 3, 3),
	(13, 5, 1, 2, 45000.00, 'SERVED', 5, NULL, '2026-11-01 11:31:00+00', '2026-11-01 11:39:00+00', '2026-11-01 11:30:00+00', '2026-11-01 11:30:00+00', 3, 3),
	(14, 6, 3, 3, 65000.00, 'SERVED', 4, NULL, '2026-11-03 11:10:00+00', '2026-11-03 11:22:00+00', '2026-11-03 11:05:00+00', '2026-11-03 11:05:00+00', 3, 3),
	(15, 6, 7, 2, 60000.00, 'SERVED', 4, NULL, '2026-11-03 11:10:00+00', '2026-11-03 11:27:00+00', '2026-11-03 11:05:00+00', '2026-11-03 11:05:00+00', 3, 3),
	(16, 6, 5, 2, 60000.00, 'SERVED', 5, NULL, '2026-11-03 11:11:00+00', '2026-11-03 11:26:00+00', '2026-11-03 11:05:00+00', '2026-11-03 11:05:00+00', 3, 3),
	(17, 6, 6, 1, 45000.00, 'SERVED', 5, 'Vegetarian guest', '2026-11-03 11:11:00+00', '2026-11-03 11:23:00+00', '2026-11-03 11:05:00+00', '2026-11-03 11:05:00+00', 3, 3),
	(18, 6, 2, 3, 50000.00, 'SERVED', 5, NULL, '2026-11-03 11:07:00+00', '2026-11-03 11:19:00+00', '2026-11-03 11:05:00+00', '2026-11-03 11:05:00+00', 3, 3),
	(19, 6, 1, 2, 45000.00, 'SERVED', 5, NULL, '2026-11-03 11:07:00+00', '2026-11-03 11:15:00+00', '2026-11-03 11:05:00+00', '2026-11-03 11:05:00+00', 3, 3),
	(20, 6, 8, 4, 30000.00, 'SERVED', 5, NULL, '2026-11-03 12:25:00+00', '2026-11-03 12:30:00+00', '2026-11-03 11:05:00+00', '2026-11-03 11:05:00+00', 3, 3),
	(21, 6, 9, 4, 30000.00, 'SERVED', 5, NULL, '2026-11-03 12:25:00+00', '2026-11-03 12:31:00+00', '2026-11-03 11:05:00+00', '2026-11-03 11:05:00+00', 3, 3),
	(22, 6, 10, 4, 25000.00, 'SERVED', 5, NULL, '2026-11-03 11:06:00+00', '2026-11-03 11:11:00+00', '2026-11-03 11:05:00+00', '2026-11-03 11:05:00+00', 3, 3),
	(23, 7, 6, 2, 45000.00, 'SERVED', 4, NULL, '2026-11-05 05:21:00+00', '2026-11-05 05:33:00+00', '2026-11-05 05:20:00+00', '2026-11-05 05:20:00+00', 6, 6),
	(24, 7, 3, 1, 65000.00, 'SERVED', 4, 'No onions', '2026-11-05 05:21:00+00', '2026-11-05 05:31:00+00', '2026-11-05 05:20:00+00', '2026-11-05 05:20:00+00', 6, 6),
	(25, 7, 10, 2, 25000.00, 'SERVED', 5, NULL, '2026-11-05 05:21:00+00', '2026-11-05 05:25:00+00', '2026-11-05 05:20:00+00', '2026-11-05 05:20:00+00', 6, 6),
	(26, 8, 5, 1, 60000.00, 'CANCELLED', NULL, NULL, NULL, NULL, '2026-11-06 10:45:00+00', '2026-11-06 10:45:00+00', 3, 3),
	(27, 8, 9, 1, 30000.00, 'CANCELLED', NULL, NULL, NULL, NULL, '2026-11-06 10:45:00+00', '2026-11-06 10:45:00+00', 3, 3),
	(28, 9, 7, 2, 60000.00, 'SERVED', 4, NULL, '2026-11-07 13:07:00+00', '2026-11-07 13:22:00+00', '2026-11-07 13:05:00+00', '2026-11-07 13:05:00+00', 3, 3),
	(29, 9, 2, 1, 50000.00, 'SERVED', 5, NULL, '2026-11-07 13:06:00+00', '2026-11-07 13:18:00+00', '2026-11-07 13:05:00+00', '2026-11-07 13:05:00+00', 3, 3),
	(30, 9, 4, 1, 70000.00, 'SERVED', 4, 'Extra spicy', '2026-11-07 13:08:00+00', '2026-11-07 13:20:00+00', '2026-11-07 13:05:00+00', '2026-11-07 13:05:00+00', 3, 3),
	(31, 9, 8, 3, 30000.00, 'SERVED', 5, NULL, '2026-11-07 13:45:00+00', '2026-11-07 13:49:00+00', '2026-11-07 13:05:00+00', '2026-11-07 13:05:00+00', 3, 3),
	(32, 9, 10, 3, 25000.00, 'SERVED', 5, NULL, '2026-11-07 13:06:00+00', '2026-11-07 13:10:00+00', '2026-11-07 13:05:00+00', '2026-11-07 13:05:00+00', 3, 3),
	(33, 10, 3, 1, 65000.00, 'COOKING', 4, NULL, '2026-11-07 14:08:00+00', NULL, '2026-11-07 14:05:00+00', '2026-11-07 14:05:00+00', 6, 6),
	(34, 10, 4, 1, 70000.00, 'QUEUED', NULL, 'Not too spicy', NULL, NULL, '2026-11-07 14:05:00+00', '2026-11-07 14:05:00+00', 6, 6),
	(35, 10, 1, 1, 45000.00, 'READY', 5, NULL, '2026-11-07 14:07:00+00', '2026-11-07 14:14:00+00', '2026-11-07 14:05:00+00', '2026-11-07 14:05:00+00', 6, 6),
	(36, 10, 9, 1, 30000.00, 'SERVED', 5, NULL, '2026-11-07 14:06:00+00', '2026-11-07 14:10:00+00', '2026-11-07 14:05:00+00', '2026-11-07 14:05:00+00', 6, 6),
	(37, 10, 10, 1, 25000.00, 'SERVED', 5, NULL, '2026-11-07 14:06:00+00', '2026-11-07 14:10:00+00', '2026-11-07 14:05:00+00', '2026-11-07 14:05:00+00', 6, 6),
	(44, 17, 4, 1, 70000.00, 'READY', 1, NULL, '2026-11-29 14:55:53.080877+00', '2026-11-29 14:55:53.080877+00', '2026-11-29 14:03:16.521894+00', '2026-11-29 14:55:53.080877+00', 16, 1),
	(45, 17, 9, 2, 30000.00, 'READY', 1, NULL, '2026-11-29 14:55:53.080877+00', '2026-11-29 14:55:53.080877+00', '2026-11-29 14:03:16.521894+00', '2026-11-29 14:55:53.080877+00', 16, 1),
	(48, 20, 4, 1, 70000.00, 'QUEUED', NULL, NULL, NULL, NULL, '2026-12-06 06:02:58.950942+00', '2026-12-06 06:02:58.950942+00', NULL, NULL),
	(49, 20, 7, 1, 60000.00, 'QUEUED', NULL, NULL, NULL, NULL, '2026-12-06 06:02:58.950942+00', '2026-12-06 06:02:58.950942+00', NULL, NULL),
	(50, 20, 10, 1, 25000.00, 'QUEUED', NULL, NULL, NULL, NULL, '2026-12-06 06:02:58.950942+00', '2026-12-06 06:02:58.950942+00', NULL, NULL),
	(51, 20, 9, 1, 30000.00, 'QUEUED', NULL, NULL, NULL, NULL, '2026-12-06 06:02:58.950942+00', '2026-12-06 06:02:58.950942+00', NULL, NULL),
	(52, 21, 6, 1, 45000.00, 'QUEUED', NULL, NULL, NULL, NULL, '2026-12-06 07:26:47.378722+00', '2026-12-06 07:26:47.378722+00', NULL, NULL),
	(53, 21, 3, 1, 65000.00, 'QUEUED', NULL, NULL, NULL, NULL, '2026-12-06 07:26:47.378722+00', '2026-12-06 07:26:47.378722+00', NULL, NULL),
	(54, 21, 9, 2, 30000.00, 'QUEUED', NULL, NULL, NULL, NULL, '2026-12-06 07:26:47.378722+00', '2026-12-06 07:26:47.378722+00', NULL, NULL),
	(55, 21, 5, 5, 60000.00, 'QUEUED', NULL, NULL, NULL, NULL, '2026-12-06 07:26:47.378722+00', '2026-12-06 07:26:47.378722+00', NULL, NULL);

--
-- Data for Name: payments; Type: TABLE DATA; Schema: public; Owner: -
--

INSERT INTO public.payments (id, payment_code, order_id, method, amount, amount_received, status, transaction_ref, received_by, paid_at, refunded_at, note, created_at, updated_at, created_by, updated_by) OVERRIDING SYSTEM VALUE VALUES
	(1, 'PAY-20261020-0001', 1, 'CASH', 253800.00, 300000.00, 'SUCCESS', NULL, 3, '2026-10-20 06:05:00+00', NULL, NULL, '2026-10-20 06:03:00+00', '2026-10-20 06:03:00+00', 3, 3),
	(2, 'PAY-20261022-0001', 2, 'CARD', 394200.00, 394200.00, 'SUCCESS', 'VCB-POS-8841207731', 3, '2026-10-22 13:40:00+00', NULL, 'Visa ****4821', '2026-10-22 13:38:00+00', '2026-10-22 13:38:00+00', 3, 3),
	(3, 'PAY-20261025-0001', 3, 'E_WALLET', 162000.00, 162000.00, 'SUCCESS', 'MOMO-2610251159-0042', 6, '2026-10-25 05:00:00+00', NULL, NULL, '2026-10-25 04:58:00+00', '2026-10-25 04:58:00+00', 6, 6),
	(4, 'PAY-20261028-0001', 4, 'CASH', 102600.00, 150000.00, 'SUCCESS', NULL, 6, '2026-10-28 06:45:00+00', NULL, NULL, '2026-10-28 06:43:00+00', '2026-10-28 06:43:00+00', 6, 6),
	(5, 'PAY-20261101-0002', 5, 'E_WALLET', 238400.00, 238400.00, 'SUCCESS', 'ZALOPAY-261101-19140087', 3, '2026-11-01 12:15:00+00', NULL, 'Paid by QR after card was declined', '2026-11-01 12:13:00+00', '2026-11-01 12:13:00+00', 3, 3),
	(6, 'PAY-20261101-0001', 5, 'CARD', 238400.00, 238400.00, 'FAILED', 'TCB-POS-5530019922', 3, NULL, NULL, 'Card declined: insufficient funds', '2026-11-01 12:13:00+00', '2026-11-01 12:13:00+00', 3, 3),
	(7, 'PAY-20261103-0001', 6, 'CARD', 1094800.00, 1094800.00, 'SUCCESS', 'VCB-POS-8841310045', 3, '2026-11-03 13:20:00+00', NULL, 'Corporate card; deposit 500k collected at booking', '2026-11-03 13:18:00+00', '2026-11-03 13:18:00+00', 3, 3),
	(8, 'PAY-20261105-0001', 7, 'CASH', 221400.00, 250000.00, 'SUCCESS', NULL, 6, '2026-11-05 06:00:00+00', NULL, NULL, '2026-11-05 05:58:00+00', '2026-11-05 05:58:00+00', 6, 6);

--
-- Data for Name: permissions; Type: TABLE DATA; Schema: public; Owner: -
--

INSERT INTO public.permissions (id, code, module, description, created_at, updated_at, created_by, updated_by) OVERRIDING SYSTEM VALUE VALUES
	(1, 'USER_MANAGE', 'USER', 'Create, edit and deactivate accounts', '2024-01-15 02:00:00+00', '2024-01-15 02:00:00+00', NULL, NULL),
	(2, 'ROLE_MANAGE', 'USER', 'Change roles and their permissions', '2024-01-15 02:00:00+00', '2024-01-15 02:00:00+00', NULL, NULL),
	(3, 'MENU_VIEW', 'MENU', 'View the menu', '2024-01-15 02:00:00+00', '2024-01-15 02:00:00+00', NULL, NULL),
	(4, 'MENU_MANAGE', 'MENU', 'Add, edit and remove dishes and categories', '2024-01-15 02:00:00+00', '2024-01-15 02:00:00+00', NULL, NULL),
	(5, 'INVENTORY_VIEW', 'INVENTORY', 'View ingredient stock', '2024-01-15 02:00:00+00', '2024-01-15 02:00:00+00', NULL, NULL),
	(6, 'INVENTORY_MANAGE', 'INVENTORY', 'Restock, edit ingredients, suppliers and recipes', '2024-01-15 02:00:00+00', '2024-01-15 02:00:00+00', NULL, NULL),
	(7, 'TABLE_VIEW', 'TABLE', 'View the floor plan', '2024-01-15 02:00:00+00', '2024-01-15 02:00:00+00', NULL, NULL),
	(8, 'TABLE_MANAGE', 'TABLE', 'Change table status and layout', '2024-01-15 02:00:00+00', '2024-01-15 02:00:00+00', NULL, NULL),
	(9, 'RESERVATION_VIEW', 'RESERVATION', 'View all reservations', '2024-01-15 02:00:00+00', '2024-01-15 02:00:00+00', NULL, NULL),
	(10, 'RESERVATION_CREATE', 'RESERVATION', 'Book a table', '2024-01-15 02:00:00+00', '2024-01-15 02:00:00+00', NULL, NULL),
	(11, 'RESERVATION_MANAGE', 'RESERVATION', 'Confirm, seat or cancel any reservation', '2024-01-15 02:00:00+00', '2024-01-15 02:00:00+00', NULL, NULL),
	(12, 'ORDER_VIEW', 'ORDER', 'View orders', '2024-01-15 02:00:00+00', '2024-01-15 02:00:00+00', NULL, NULL),
	(13, 'ORDER_CREATE', 'ORDER', 'Place an order', '2024-01-15 02:00:00+00', '2024-01-15 02:00:00+00', NULL, NULL),
	(14, 'ORDER_CANCEL', 'ORDER', 'Cancel an order', '2024-01-15 02:00:00+00', '2024-01-15 02:00:00+00', NULL, NULL),
	(15, 'KITCHEN_VIEW', 'KITCHEN', 'View the kitchen queue', '2024-01-15 02:00:00+00', '2024-01-15 02:00:00+00', NULL, NULL),
	(16, 'KITCHEN_UPDATE', 'KITCHEN', 'Update cooking status of order lines', '2024-01-15 02:00:00+00', '2024-01-15 02:00:00+00', NULL, NULL),
	(17, 'PAYMENT_PROCESS', 'PAYMENT', 'Take payments', '2024-01-15 02:00:00+00', '2024-01-15 02:00:00+00', NULL, NULL),
	(18, 'PAYMENT_REFUND', 'PAYMENT', 'Refund payments', '2024-01-15 02:00:00+00', '2024-01-15 02:00:00+00', NULL, NULL),
	(19, 'REVIEW_CREATE', 'REVIEW', 'Write a review', '2024-01-15 02:00:00+00', '2024-01-15 02:00:00+00', NULL, NULL),
	(20, 'REVIEW_MODERATE', 'REVIEW', 'Hide or show reviews', '2024-01-15 02:00:00+00', '2024-01-15 02:00:00+00', NULL, NULL),
	(21, 'REPORT_VIEW', 'REPORT', 'View sales and stock reports', '2024-01-15 02:00:00+00', '2024-01-15 02:00:00+00', NULL, NULL);

--
-- Data for Name: reservation_tables; Type: TABLE DATA; Schema: public; Owner: -
--

INSERT INTO public.reservation_tables (reservation_id, table_id, created_at) VALUES
	(1, 3, '2026-10-18 14:10:00+00'),
	(2, 6, '2026-10-21 08:45:00+00'),
	(3, 7, '2026-10-26 03:02:00+00'),
	(4, 1, '2026-10-29 01:30:00+00'),
	(5, 8, '2026-11-01 02:20:00+00'),
	(6, 5, '2026-11-05 06:00:00+00'),
	(7, 7, '2026-11-06 10:30:00+00'),
	(7, 6, '2026-11-06 10:30:00+00'),
	(8, 4, '2026-11-06 04:15:00+00'),
	(9, 2, '2026-11-07 02:05:00+00'),
	(10, 9, '2026-11-07 03:20:00+00'),
	(13, 9, '2026-11-14 14:37:08.530883+00'),
	(18, 8, '2026-11-27 16:38:10.594569+00');

--
-- Data for Name: reviews; Type: TABLE DATA; Schema: public; Owner: -
--

INSERT INTO public.reviews (id, order_item_id, rating, comment, is_visible, created_at, updated_at, created_by, updated_by) OVERRIDING SYSTEM VALUE VALUES
	(1, 3, 5, 'Proper phin coffee, just like home.', true, '2026-10-20 08:33:00+00', '2026-10-20 08:33:00+00', 7, 7),
	(2, 2, 4, 'Very fresh rolls, peanut sauce could be thicker.', true, '2026-10-20 08:32:00+00', '2026-10-20 08:32:00+00', 7, 7),
	(3, 1, 5, 'Broth is rich and clear, beef was perfectly rare.', true, '2026-10-20 08:30:00+00', '2026-10-20 08:30:00+00', 7, 7),
	(4, 6, 3, 'Asked for medium spicy but it was still very hot.', true, '2026-10-23 01:12:00+00', '2026-10-23 01:12:00+00', 8, 8),
	(5, 4, 5, 'The kids loved the grilled pork patties.', true, '2026-10-23 01:10:00+00', '2026-10-23 01:10:00+00', 8, 8),
	(6, 8, 4, 'Juicy and smoky pork chop, generous portion.', true, '2026-10-25 12:45:00+00', '2026-10-25 12:45:00+00', 9, 9),
	(7, 13, 1, 'Rice paper was dry and the delivery guy was rude!!!', false, '2026-11-01 14:02:00+00', '2026-11-01 14:02:00+00', 10, 10),
	(8, 12, 4, 'Broth packed separately so the noodles stayed firm.', true, '2026-11-01 14:00:00+00', '2026-11-01 14:00:00+00', 10, 10),
	(9, 20, 5, 'Everyone at the company dinner ordered a second round.', true, '2026-11-04 02:00:00+00', '2026-11-04 02:00:00+00', 7, 7),
	(10, 23, 4, 'Tofu was crispy and the tomato sauce well balanced.', true, '2026-11-05 11:20:00+00', '2026-11-05 11:20:00+00', 9, 9);

--
-- Data for Name: role_permissions; Type: TABLE DATA; Schema: public; Owner: -
--

INSERT INTO public.role_permissions (role_id, permission_id, granted_at, granted_by) VALUES
	(1, 1, '2024-01-15 02:00:00+00', NULL),
	(2, 1, '2024-01-15 02:00:00+00', NULL),
	(1, 2, '2024-01-15 02:00:00+00', NULL),
	(1, 3, '2024-01-15 02:00:00+00', NULL),
	(2, 3, '2024-01-15 02:00:00+00', NULL),
	(3, 3, '2024-01-15 02:00:00+00', NULL),
	(4, 3, '2024-01-15 02:00:00+00', NULL),
	(5, 3, '2024-01-15 02:00:00+00', NULL),
	(1, 4, '2024-01-15 02:00:00+00', NULL),
	(2, 4, '2024-01-15 02:00:00+00', NULL),
	(1, 5, '2024-01-15 02:00:00+00', NULL),
	(2, 5, '2024-01-15 02:00:00+00', NULL),
	(4, 5, '2024-01-15 02:00:00+00', NULL),
	(1, 6, '2024-01-15 02:00:00+00', NULL),
	(2, 6, '2024-01-15 02:00:00+00', NULL),
	(1, 7, '2024-01-15 02:00:00+00', NULL),
	(2, 7, '2024-01-15 02:00:00+00', NULL),
	(3, 7, '2024-01-15 02:00:00+00', NULL),
	(1, 8, '2024-01-15 02:00:00+00', NULL),
	(2, 8, '2024-01-15 02:00:00+00', NULL),
	(3, 8, '2024-01-15 02:00:00+00', NULL),
	(1, 9, '2024-01-15 02:00:00+00', NULL),
	(2, 9, '2024-01-15 02:00:00+00', NULL),
	(3, 9, '2024-01-15 02:00:00+00', NULL),
	(1, 10, '2024-01-15 02:00:00+00', NULL),
	(2, 10, '2024-01-15 02:00:00+00', NULL),
	(3, 10, '2024-01-15 02:00:00+00', NULL),
	(5, 10, '2024-01-15 02:00:00+00', NULL),
	(1, 11, '2024-01-15 02:00:00+00', NULL),
	(2, 11, '2024-01-15 02:00:00+00', NULL),
	(1, 12, '2024-01-15 02:00:00+00', NULL),
	(2, 12, '2024-01-15 02:00:00+00', NULL),
	(3, 12, '2024-01-15 02:00:00+00', NULL),
	(4, 12, '2024-01-15 02:00:00+00', NULL),
	(1, 13, '2024-01-15 02:00:00+00', NULL),
	(2, 13, '2024-01-15 02:00:00+00', NULL),
	(3, 13, '2024-01-15 02:00:00+00', NULL),
	(5, 13, '2024-01-15 02:00:00+00', NULL),
	(1, 14, '2024-01-15 02:00:00+00', NULL),
	(2, 14, '2024-01-15 02:00:00+00', NULL),
	(3, 14, '2024-01-15 02:00:00+00', NULL),
	(1, 15, '2024-01-15 02:00:00+00', NULL),
	(2, 15, '2024-01-15 02:00:00+00', NULL),
	(4, 15, '2024-01-15 02:00:00+00', NULL),
	(1, 16, '2024-01-15 02:00:00+00', NULL),
	(2, 16, '2024-01-15 02:00:00+00', NULL),
	(4, 16, '2024-01-15 02:00:00+00', NULL),
	(1, 17, '2024-01-15 02:00:00+00', NULL),
	(2, 17, '2024-01-15 02:00:00+00', NULL),
	(3, 17, '2024-01-15 02:00:00+00', NULL);
INSERT INTO public.role_permissions (role_id, permission_id, granted_at, granted_by) VALUES
	(1, 18, '2024-01-15 02:00:00+00', NULL),
	(2, 18, '2024-01-15 02:00:00+00', NULL),
	(5, 19, '2024-01-15 02:00:00+00', NULL),
	(1, 20, '2024-01-15 02:00:00+00', NULL),
	(2, 20, '2024-01-15 02:00:00+00', NULL),
	(1, 21, '2024-01-15 02:00:00+00', NULL),
	(2, 21, '2024-01-15 02:00:00+00', NULL);

--
-- Data for Name: staff_profiles; Type: TABLE DATA; Schema: public; Owner: -
--

INSERT INTO public.staff_profiles (user_id, employee_code, hire_date, employment_type, monthly_salary, emergency_contact_name, emergency_contact_phone, termination_date, created_at, updated_at, created_by, updated_by) VALUES
	(1, 'EMP-0001', '2024-01-15', 'FULL_TIME', 30000000.00, 'Nguyễn Thị Hoa', '0909111000', NULL, '2024-01-15 02:00:00+00', '2024-01-15 02:00:00+00', 1, 1),
	(2, 'EMP-0003', '2024-02-01', 'FULL_TIME', 25000000.00, 'Trần Văn Quang', '0909333000', NULL, '2024-02-01 01:30:00+00', '2024-02-01 01:30:00+00', 1, 1),
	(3, 'EMP-0004', '2025-03-10', 'FULL_TIME', 9000000.00, 'Lê Thị Thu', '0909444000', NULL, '2025-03-10 03:00:00+00', '2025-03-10 03:00:00+00', 1, 1),
	(4, 'EMP-0002', '2024-01-20', 'FULL_TIME', 18000000.00, 'Phạm Thị Lan', '0909222000', NULL, '2024-01-20 00:00:00+00', '2024-01-20 00:00:00+00', 1, 1),
	(5, 'EMP-0005', '2025-08-01', 'PART_TIME', 7500000.00, NULL, NULL, NULL, '2025-08-01 00:00:00+00', '2025-08-01 00:00:00+00', 2, 2),
	(6, 'EMP-0006', '2025-09-15', 'PART_TIME', 6000000.00, 'Võ Văn Bình', '0909666000', NULL, '2025-09-15 03:00:00+00', '2025-09-15 03:00:00+00', 2, 2);

--
-- Name: carts_id_seq; Type: SEQUENCE SET; Schema: public; Owner: -
--

SELECT pg_catalog.setval('public.carts_id_seq', 15, true);

--
-- Name: categories_id_seq; Type: SEQUENCE SET; Schema: public; Owner: -
--

SELECT pg_catalog.setval('public.categories_id_seq', 8, true);

--
-- Name: delivery_order_items_id_seq; Type: SEQUENCE SET; Schema: public; Owner: -
--

SELECT pg_catalog.setval('public.delivery_order_items_id_seq', 1, false);

--
-- Name: delivery_orders_id_seq; Type: SEQUENCE SET; Schema: public; Owner: -
--

SELECT pg_catalog.setval('public.delivery_orders_id_seq', 1, false);

--
-- Name: ingredients_id_seq; Type: SEQUENCE SET; Schema: public; Owner: -
--

SELECT pg_catalog.setval('public.ingredients_id_seq', 12, true);

--
-- Name: inventory_transactions_id_seq; Type: SEQUENCE SET; Schema: public; Owner: -
--

SELECT pg_catalog.setval('public.inventory_transactions_id_seq', 9, true);

--
-- Name: menu_items_id_seq; Type: SEQUENCE SET; Schema: public; Owner: -
--

SELECT pg_catalog.setval('public.menu_items_id_seq', 10, true);

--
-- Name: order_items_id_seq; Type: SEQUENCE SET; Schema: public; Owner: -
--

SELECT pg_catalog.setval('public.order_items_id_seq', 58, true);

--
-- Name: orders_id_seq; Type: SEQUENCE SET; Schema: public; Owner: -
--

SELECT pg_catalog.setval('public.orders_id_seq', 24, true);

--
-- Name: payments_id_seq; Type: SEQUENCE SET; Schema: public; Owner: -
--

SELECT pg_catalog.setval('public.payments_id_seq', 8, true);

--
-- Name: permissions_id_seq; Type: SEQUENCE SET; Schema: public; Owner: -
--

SELECT pg_catalog.setval('public.permissions_id_seq', 21, true);

--
-- Name: refresh_tokens_id_seq; Type: SEQUENCE SET; Schema: public; Owner: -
--

SELECT pg_catalog.setval('public.refresh_tokens_id_seq', 40, true);

--
-- Name: reservations_id_seq; Type: SEQUENCE SET; Schema: public; Owner: -
--

SELECT pg_catalog.setval('public.reservations_id_seq', 36, true);

--
-- Name: restaurant_tables_id_seq; Type: SEQUENCE SET; Schema: public; Owner: -
--

SELECT pg_catalog.setval('public.restaurant_tables_id_seq', 10, true);

--
-- Name: reviews_id_seq; Type: SEQUENCE SET; Schema: public; Owner: -
--

SELECT pg_catalog.setval('public.reviews_id_seq', 10, true);

--
-- Name: roles_id_seq; Type: SEQUENCE SET; Schema: public; Owner: -
--

SELECT pg_catalog.setval('public.roles_id_seq', 5, true);

--
-- Name: suppliers_id_seq; Type: SEQUENCE SET; Schema: public; Owner: -
--

SELECT pg_catalog.setval('public.suppliers_id_seq', 10, true);

--
-- Name: users_id_seq; Type: SEQUENCE SET; Schema: public; Owner: -
--

SELECT pg_catalog.setval('public.users_id_seq', 16, true);

--

ALTER TABLE public.roles ENABLE TRIGGER USER;
ALTER TABLE public.users ENABLE TRIGGER USER;
ALTER TABLE public.reservations ENABLE TRIGGER USER;
ALTER TABLE public.restaurant_tables ENABLE TRIGGER USER;
ALTER TABLE public.orders ENABLE TRIGGER USER;
ALTER TABLE public.carts ENABLE TRIGGER USER;
ALTER TABLE public.categories ENABLE TRIGGER USER;
ALTER TABLE public.menu_items ENABLE TRIGGER USER;
ALTER TABLE public.cart_items ENABLE TRIGGER USER;
ALTER TABLE public.customer_profiles ENABLE TRIGGER USER;
ALTER TABLE public.suppliers ENABLE TRIGGER USER;
ALTER TABLE public.ingredients ENABLE TRIGGER USER;
ALTER TABLE public.inventory_transactions ENABLE TRIGGER USER;
ALTER TABLE public.menu_item_ingredients ENABLE TRIGGER USER;
ALTER TABLE public.order_deliveries ENABLE TRIGGER USER;
ALTER TABLE public.order_items ENABLE TRIGGER USER;
ALTER TABLE public.payments ENABLE TRIGGER USER;
ALTER TABLE public.permissions ENABLE TRIGGER USER;
ALTER TABLE public.reservation_tables ENABLE TRIGGER USER;
ALTER TABLE public.reviews ENABLE TRIGGER USER;
ALTER TABLE public.role_permissions ENABLE TRIGGER USER;
ALTER TABLE public.staff_profiles ENABLE TRIGGER USER;

COMMIT;
