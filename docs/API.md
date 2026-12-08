# API Reference

> **Live API map:** log into the web app as an **ADMIN or MANAGER** and choose **profile menu → API map**
> (or open **http://localhost:8080/swagger-ui.html**).
> It is generated from the code, so it is always current: every endpoint grouped by area
> (selector at the top right), request/response schemas with validation rules, and "Try it out".
> Click **Authorize** and paste a token from `POST /api/auth/login`; if you are logged into the web
> app in the same browser, its token is used automatically.
> Raw OpenAPI 3 spec: `/v3/api-docs` (JSON) or `/v3/api-docs.yaml`. For Postman:
> `curl http://localhost:8080/v3/api-docs.yaml -o openapi.yaml`, then **Import**.
> The spec is limited to ADMIN and MANAGER users; anyone else gets 401/403 (see `APP_API_DOCS_PUBLIC` in DEPLOYMENT.md).
>
> This page is the hand-written overview; when the two disagree, Swagger UI is right.

Base URL: `http://localhost:8080` in development (the Vite dev server on `:5173` proxies `/api`).
All request and response bodies are JSON unless noted.

## Authentication

The API uses stateless JWT bearer tokens.

1. `POST /api/auth/login` returns an access token (valid **15 minutes**) and a refresh token (valid **7 days**).
2. Send the access token on every protected request:
   ```
   Authorization: Bearer <token>
   ```
3. When it expires, call `POST /api/auth/refresh` with the refresh token to get a new pair.
4. `POST /api/auth/logout` revokes the refresh token.

Roles: `ADMIN`, `MANAGER`, `CASHIER`, `COOK`, `CUSTOMER`.

### Access rules

| Path | Access |
|---|---|
| `/api/auth/**` | Public |
| `/api/bookings/**` | Public (`GET /api/bookings/my` checks login itself) |
| `GET /api/menu` | Public |
| `/api/menu-items/**`, `/api/categories` | ADMIN, MANAGER |
| `/api/cart/**` | CUSTOMER |
| `/api/admin/**` | ADMIN |
| `/api/dashboard/**`, `/api/inventory/**`, `/api/ingredients/**` | ADMIN, MANAGER |
| `/api/pos/**` | CASHIER, MANAGER, ADMIN |
| `/api/kitchen/**` | COOK, MANAGER, ADMIN |
| any other `/api/**` | any logged-in user |

## Errors

Most errors use this shape:

```json
{
  "code": "CONFLICT",
  "message": "Order can no longer be cancelled",
  "fieldErrors": { "email": "Email is not valid" },
  "path": "/api/pos/orders/12/cancel",
  "timestamp": "2026-12-06T15:42:03.479Z"
}
```

`fieldErrors` is filled for validation failures (`400`) and empty otherwise.
The booking endpoints use an older shape: `{ "timestamp", "status", "message", "errors" }`.

| Status | Meaning |
|---|---|
| `400` | Validation failed or the request is invalid |
| `401` | Missing, invalid or expired access token |
| `403` | Logged in, but the role is not allowed |
| `404` | Resource not found |
| `409` | Conflict with current state (duplicate value, slot full, order already started …) |

## Pagination and sorting

List endpoints that page return:

```json
{ "content": [ ... ], "page": 0, "size": 20, "totalElements": 57, "totalPages": 3 }
```

- `page` is zero-based. `size` must be `10`, `20`, `50` or `100`.
- `sort` can be repeated and has the form `field:asc` or `field:desc`, e.g. `?sort=price:desc&sort=name`.
  Unknown fields return `400`.

---

## Auth — `/api/auth`

| Method | Path | Body | Returns |
|---|---|---|---|
| POST | `/api/auth/register` | `RegisterRequest` | `201`, message. Creates a `CUSTOMER` |
| POST | `/api/auth/login` | `{ email, password }` | `AuthResponse` |
| POST | `/api/auth/refresh` | `{ refreshToken }` | `AuthResponse` |
| POST | `/api/auth/logout` | `{ refreshToken }` | `204` |
| GET | `/api/me` | – | `{ email, roles }` for the current token |

```jsonc
// RegisterRequest
{ "name": "An Nguyen",         // 2–50 chars
  "email": "an@example.com",
  "password": "secret123" }     // 8–72 chars, at least one letter and one number

// AuthResponse
{ "token": "<jwt>", "refreshToken": "<token>", "name": "An Nguyen",
  "email": "an@example.com", "role": "CUSTOMER" }
```

## Menu — `/api/menu`, `/api/menu-items`, `/api/categories`

| Method | Path | Access | Notes |
|---|---|---|---|
| GET | `/api/menu` | Public | Dishes shown to customers |
| GET | `/api/categories` | ADMIN, MANAGER | Category options |
| GET | `/api/menu-items` | ADMIN, MANAGER | Paged. Filters: `keyword`, `categoryId`, `minPrice`, `maxPrice`, `available`, `vegetarian`, `spicy` |
| GET | `/api/menu-items/{id}` | ADMIN, MANAGER | |
| POST | `/api/menu-items` | ADMIN, MANAGER | `201` |
| PUT | `/api/menu-items/{id}` | ADMIN, MANAGER | |
| DELETE | `/api/menu-items/{id}` | ADMIN, MANAGER | `204`, soft delete |

```jsonc
// MenuItemRequest
{ "sku": "PHO-001",                // 2–4 capital letters, dash, 3–4 digits
  "name": "Beef Pho", "description": "…",
  "categoryId": 1,
  "price": 65000, "costPrice": 30000,
  "preparationTimeMinutes": 15,    // 1–180
  "calories": 450,                 // 0–5000, optional
  "vegetarian": false,
  "spiceLevel": 1,                 // 0–5
  "available": true,
  "imageUrl": "https://…" }
```

## Bookings — `/api/bookings`

| Method | Path | Notes |
|---|---|---|
| POST | `/api/bookings` | Table reservation, `201`. Linked to the user when a token is sent. `409` when the slot is full |
| GET | `/api/bookings/my` | The logged-in user's reservations (`401` without a token) |
| POST | `/api/bookings/delivery` | Delivery request, `201` |

```jsonc
// CreateTableReservationRequest
{ "customerName": "An", "date": "2026-12-24", "time": "19:00",
  "guests": 4,                     // 1–50
  "area": "Indoor", "phone": "0901234567", "note": "Window seat" }

// CreateDeliveryOrderRequest
{ "customerName": "An", "phone": "0901234567", "address": "12 Le Loi, District 1",
  "note": "", "items": [ { "productName": "Beef Pho", "quantity": 2 } ] }   // 1–30 lines
```

## Cart — `/api/cart` (CUSTOMER)

Each customer has one active cart. Every call returns the updated `CartResponse`.

| Method | Path | Body |
|---|---|---|
| GET | `/api/cart` | – |
| POST | `/api/cart/items` | `{ menuItemId, quantity (1–100), note }` |
| PUT | `/api/cart/items/{menuItemId}` | `{ quantity (0–100), note }`. `0` removes the item |
| DELETE | `/api/cart/items/{menuItemId}` | – |
| PATCH | `/api/cart` | `{ orderType: "TAKEAWAY" \| "DELIVERY", note }` |
| DELETE | `/api/cart` | – (empties the cart) |
| POST | `/api/cart/checkout` | `{ recipientName, recipientPhone, deliveryAddress }` (optional). Deducts recipe stock; `409` when an ingredient is short (see Stock) |

Checkout returns `201` with `{ orderId, orderCode, orderType, status, totalAmount, message }`.

## Cashier POS — `/api/pos` (CASHIER, MANAGER, ADMIN)

| Method | Path | Body | Notes |
|---|---|---|---|
| GET | `/api/pos/tables` | – | Table map with status |
| PATCH | `/api/pos/tables/{id}/status` | `{ status }` | `AVAILABLE`, `OCCUPIED`, `RESERVED`; any other value sets `OUT_OF_SERVICE` |
| GET | `/api/pos/reservations` | – | All reservations, by start time |
| POST | `/api/pos/reservations/{id}/seat` | `{ tableNumber }` | Seat a reservation at a table |
| GET | `/api/pos/orders/unpaid` | – | Open orders, each with `status` and `cancellable` |
| POST | `/api/pos/orders` | `CreateOrderRequest` | `201`. Opens a dine-in order or adds dishes to the table's open order. Deducts recipe stock; `409` when an ingredient is short (see Stock) |
| POST | `/api/pos/orders/{id}/pay` | `{ paymentMethod, amountReceived }` | Completes the order and frees the table |
| POST | `/api/pos/orders/{id}/cancel` | – | Only while the kitchen has not started; otherwise `409`. Gives the order's stock back |

```jsonc
// CreateOrderRequest
{ "tableId": 3, "guestCount": 2,
  "items": [ { "menuItemId": 7, "quantity": 2 } ] }   // quantity 1–99

// PaymentRequest — paymentMethod: CASH | CARD | BANK_TRANSFER | E_WALLET (default CASH)
{ "paymentMethod": "CASH", "amountReceived": 200000 }
```

`pay` and `cancel` return `{ unpaidOrders, tables }` so the screen can refresh in one call.

## Kitchen — `/api/kitchen` (COOK, MANAGER, ADMIN)

| Method | Path | Notes |
|---|---|---|
| GET | `/api/kitchen/tickets` | Open tickets (items `QUEUED`, `COOKING`, `READY`) |
| GET | `/api/kitchen/stream` | `text/event-stream` (Server-Sent Events) that pushes ticket updates |
| PATCH | `/api/kitchen/items/{itemId}/advance` | `QUEUED → COOKING → READY` |
| POST | `/api/kitchen/tickets/{orderId}/bump` | Marks every remaining item of the order `READY` |

The stream needs the `Authorization` header, so browsers read it with `fetch` instead of `EventSource`
(see `frontend/src/services/kitchenService.ts`).

## Inventory — `/api/ingredients`, `/api/inventory` (ADMIN, MANAGER)

| Method | Path | Notes |
|---|---|---|
| GET | `/api/ingredients` | Paged. Filters: `keyword`, `category`, `supplierId`, `stockStatus`, `active`, `minStock`, `maxStock` |
| GET | `/api/ingredients/stats` | Counts by stock status |
| GET | `/api/ingredients/options` | Categories, units and suppliers for forms |
| GET | `/api/ingredients/{id}` | |
| POST | `/api/ingredients` | `201` |
| PUT | `/api/ingredients/{id}` | |
| DELETE | `/api/ingredients/{id}` | `204` |
| POST | `/api/ingredients/{id}/adjust` | `{ type, quantity, note }`. `type`: `RESTOCK`, `WASTE`, `ADJUSTMENT` (`INITIAL`, `USAGE` and `RETURN` are written by the system) |
| GET | `/api/ingredients/{id}/transactions` | Paged stock-movement history (default size 10) |
| GET | `/api/inventory/items` | Simple stock list |
| POST | `/api/inventory/items/{id}/restock` | `{ amount }` |

```jsonc
// IngredientRequest
{ "sku": "ING-001", "name": "Rice noodles", "category": "Dry goods", "unit": "kg",
  "stockQuantity": 20, "reorderLevel": 5, "costPerUnit": 30000,
  "supplierId": 2, "active": true }
```

### Stock

- Stock moves when an order is **placed** (POS order or cart checkout), not when the kitchen
  cooks it. Every non-optional recipe line of every new item is deducted in the same
  transaction; if any ingredient is short the whole order is rejected with `409`
  (`Not enough Beef sirloin for "Pho bo" (need 0.300 kg, available 0.200 kg)`) and nothing
  reaches the kitchen. Orders are therefore served first placed, first served.
- Each deduction is a `USAGE` movement linked to its order item (`orderItemId` in the
  transaction history). Cancelling an order writes matching `RETURN` movements.
- Quantities keep 3 decimals. Recipe units convert to the ingredient's unit (g↔kg, ml↔l, same
  unit); the database rejects recipe lines that cannot convert or come to less than 0.001
  stock units.

## Dashboard — `/api/dashboard` (ADMIN, MANAGER)

| Method | Path | Query |
|---|---|---|
| GET | `/api/dashboard/revenue` | `days` (default 7) — daily revenue |
| GET | `/api/dashboard/bestsellers` | `limit` (default 5) |
| GET | `/api/dashboard/ratings` | – average rating per dish |

## User administration — `/api/admin/users` (ADMIN)

| Method | Path | Notes |
|---|---|---|
| GET | `/api/admin/users` | Paged (default size 10). Filters: `keyword`, `role`, `active`; `sort` |
| GET | `/api/admin/users/{id}` | |
| POST | `/api/admin/users` | `201`. `{ name, email, password (8–72), role: ADMIN \| MANAGER \| CASHIER \| COOK }` |
| PATCH | `/api/admin/users/{id}/role` | `{ role }`, any role including `CUSTOMER` |
| PATCH | `/api/admin/users/{id}/deactivate` | An admin cannot deactivate their own account |
| PATCH | `/api/admin/users/{id}/reactivate` | |
