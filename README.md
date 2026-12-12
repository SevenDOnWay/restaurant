# Restaurant Management System

A full-stack restaurant app: customers browse the menu, book tables and order online; staff run the
cashier POS, the kitchen display, inventory, menu and user administration.

- **Backend:** Spring Boot 4.1 (Java 25), Spring Security with JWT, JPA + `JdbcTemplate`
- **Frontend:** React 19 + TypeScript, Vite 8, React Router
- **Database:** PostgreSQL (hosted on [Neon](https://neon.tech)), schema with triggers and PL/pgSQL functions
- **Deployment:** one Docker image (frontend bundled into the Spring Boot jar), deployed to Render

## Features

| Area | Who | What |
|---|---|---|
| Menu & home | Everyone | Public menu with categories, prices, dietary flags |
| Booking | Everyone | Table reservations and delivery requests |
| Cart & checkout | Customer | One active cart, takeaway or delivery checkout |
| Cashier POS (`/pos`) | Cashier, Manager, Admin | Table map, seat reservations, open orders, settle bills, cancel orders the kitchen has not started |
| Kitchen display (`/kitchen`) | Cook, Manager, Admin | Live tickets over Server-Sent Events, advance items, bump tickets |
| Inventory (`/inventory`) | Manager, Admin | Ingredients, stock movements with an audit trail, low-stock status |
| Menu management (`/menu-management`) | Manager, Admin | Create, edit and delete dishes |
| Dashboard (`/admin`) | Manager, Admin | Revenue, best sellers, ratings |
| Users (`/admin/users`) | Admin | Create staff, change roles, deactivate accounts |
| Email notifications | Customers, guests | Booking confirmation, receipt, order received, order ready (see [below](#email-notifications)) |

Roles: `ADMIN`, `MANAGER`, `CASHIER`, `COOK`, `CUSTOMER`. Customers register themselves; staff accounts are created by an admin.

## Project structure

```
restaurant/
├── backend/               Spring Boot app (Maven, package org.example.backend.<module>)
│   └── src/main/resources/static/   built frontend, served by Spring Boot
├── frontend/              React + Vite app (build output goes into backend static/)
├── database/
│   ├── schema.sql         full PostgreSQL schema (tables, triggers, functions, views)
│   ├── seed-data.sql      demo data
│   └── er.mmd             Mermaid ER diagram
├── docs/
│   ├── API.md             REST API reference
│   ├── DEPLOYMENT.md      Docker, Render and database deployment
│   ├── diagrams/          DocDiagram sources (.docd) and rendered SVG/PNG
│   └── CONTRIBUTING.md    branches, commits and coding standards
├── tools/docdiagram/     diagram compiler sized for Google Docs (npm run diagrams)
├── Dockerfile             3-stage build: frontend → backend jar → JRE runtime
├── docker-compose.yml     run locally against Neon or a local Postgres
└── .env.example           environment variables template
```

## Getting started

### Prerequisites

- Java 25 (Temurin) — Maven comes with the `mvnw` wrapper
- Node.js 22 and npm
- A PostgreSQL database: a Neon project, or Docker for a local one
- `psql` (optional, to load the schema by hand)

### 1. Configure the environment

```powershell
Copy-Item .env.example .env
```

Fill in `SPRING_DATASOURCE_URL`, `SPRING_DATASOURCE_USERNAME`, `SPRING_DATASOURCE_PASSWORD` and
`APP_JWT_SECRET` (at least 32 characters). Leave `APP_API_DOCS_PUBLIC=false` so the
API map stays limited to ADMIN and MANAGER users. To send emails, also fill in the `MAIL_*` values
(see [Email notifications](#email-notifications)); without them the app runs and only logs the emails.
**Never commit `.env`.**

> **Which `.env` is read?** On start-up the backend looks for `.env` in the folder it is started from,
> then in its parent, and uses **only the first file it finds**. `.\mvnw spring-boot:run` inside
> `backend/` reads `backend/.env` if it exists; IntelliJ started from the project root reads the root
> `.env`. Keep a single `.env` (the root one is simplest), or set the run configuration's working
> directory. Restart the backend after editing it.

### 2. Create the database

For a new, empty database (set `$env:DATABASE_URL` to its `postgresql://…` connection string first):

```powershell
psql $env:DATABASE_URL -v ON_ERROR_STOP=1 -f database/schema.sql
psql $env:DATABASE_URL -v ON_ERROR_STOP=1 -f database/seed-data.sql
```

Using Docker instead? Skip this step: `docker compose --profile local ...` creates and seeds a
local database for you (see below).

### 3a. Run for development (hot reload)

Backend on http://localhost:8080:

```powershell
cd backend
.\mvnw spring-boot:run
```

Frontend on http://localhost:5173 (proxies `/api` to the backend):

```powershell
cd frontend
npm install
npm run dev
```

### 3b. Run with Docker

```powershell
docker compose up --build                              # app + Neon database from .env
docker compose --profile local up --build app-local    # app + local Postgres, seeded
```

Open http://localhost:8080. The local Postgres is also reachable on `localhost:5433`
(user, password and database: `restaurant`). Run `docker compose --profile local down -v` to wipe and re-seed it.

## Email notifications

The backend sends these emails (HTML with a plain-text fallback):

| Email | When | Sent to |
|---|---|---|
| Booking confirmed | A table booking is saved | The logged-in user's email, or the optional email a guest typed on the booking form |
| Receipt | The cashier settles a bill in the POS | The address typed in **Email receipt to** in the payment dialog, else the customer's account email |
| Order received | A customer checks out their cart | The customer's account email |
| Order ready / on its way | The kitchen marks a takeaway or delivery order ready | The customer's account email (dine-in orders get no email) |

Each email is sent only after the booking, payment or order is saved, on a background thread, so a
slow or broken mail server never slows down or fails the request; problems are only logged.
The code lives in `backend/src/main/java/org/example/backend/notification/`.

### Set up a mail provider

Set these in `.env` (see the comments in `.env.example`), then restart the backend:

| Provider | Use for | `MAIL_HOST` | `MAIL_PORT` | `MAIL_USERNAME` / `MAIL_PASSWORD` |
|---|---|---|---|---|
| none (`MAIL_ENABLED=false`) | default | | | Emails are only logged |
| [Mailtrap](https://mailtrap.io) sandbox | testing | `sandbox.smtp.mailtrap.io` | `2525` | Email Testing > Inboxes > SMTP |
| [Ethereal](https://ethereal.email) | testing, no sign-up | `smtp.ethereal.email` | `587` | "Create Ethereal Account" |
| Gmail | real delivery | `smtp.gmail.com` | `587` | Full Gmail address / 16-letter **App password** |

Mailtrap and Ethereal catch every email in their own web inbox: nothing reaches a real address, so
any customer email works for testing. For real inboxes use Gmail:

1. Turn on 2-Step Verification for the Gmail account.
2. Create an App password at <https://myaccount.google.com/apppasswords>. It is 4 groups of 4
   letters; paste it **without spaces** (16 letters). Your normal Gmail password does not work.
3. Set `MAIL_ENABLED=true`, `MAIL_USERNAME` and `MAIL_FROM` to the Gmail address, `MAIL_PASSWORD` to the App password.

### Test it

Run the app (step 3a), keep the backend log in view, and use a testing provider:

1. **Receipt:** log in as staff, open `/pos`, place an order for a table, open the bill, type an
   address in **Email receipt to** and confirm.
2. **Order received:** log out, log in as a **customer** (the cart is customer-only; staff get 403),
   add dishes, check out as takeaway or delivery.
3. **Order ready:** log in as staff, open `/kitchen` and bump that order's ticket. Takeaway gets
   "ready for pickup", delivery "on its way". Bumping again (served) sends nothing.
4. **Booking:** book a table on `/booking` while logged out and fill in the optional email.

### Troubleshooting

| Backend log | Cause / fix |
|---|---|
| `email disabled, would send "…" to …` | `MAIL_ENABLED` is not `true` or `MAIL_USERNAME` is empty in the `.env` the backend reads (see *Which `.env` is read?*). Restart after editing |
| `Could not send "…": … Authentication failed` | Wrong username or password. For Gmail use the full address and a 16-letter App password |
| `Sent "…" to …` but nothing arrives | A testing provider never delivers to real inboxes: look in its web inbox. With Gmail, check spam; some temporary-email sites block new senders |
| `… no email address …, skipped` | Nobody to send to: a walk-in order with no address typed, or a guest booking without an email |

## Common commands

| Task | Command |
|---|---|
| Backend tests | `cd backend; .\mvnw test` (needs a database in `.env`) |
| Frontend lint | `cd frontend; npm run lint` |
| Production frontend build | `cd frontend; npm run build` (writes into `backend/src/main/resources/static`) |
| Package the jar | `cd backend; .\mvnw clean package` |
| Build the Docker image | `docker build -t restaurant .` |

## Documentation

- **Live API map (Swagger UI):** log in as an ADMIN or MANAGER, then **profile menu → API map**
  (or open http://localhost:8080/swagger-ui.html). Generated from the code.
- [API reference](docs/API.md)
- [Deployment guide](docs/DEPLOYMENT.md)
- [Contributing and coding standards](docs/CONTRIBUTING.md)
- [Architecture diagram](docs/diagrams/architecture.svg) (source: [architecture.docd](docs/diagrams/architecture.docd); PNG for Google Docs alongside, see [DocDiagram](tools/docdiagram/README.md))
- [Order data-flow diagram](docs/diagrams/order-flow.svg)
- Database ER diagram: [users](docs/diagrams/er-1-users.svg), [menu and inventory](docs/diagrams/er-2-menu.svg), [orders and payments](docs/diagrams/er-3-orders.svg), [reservations](docs/diagrams/er-4-reservations.svg) (generated from [database/er.mmd](database/er.mmd))
