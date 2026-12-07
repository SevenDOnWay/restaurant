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
│   └── CONTRIBUTING.md    branches, commits and coding standards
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
API map stays limited to ADMIN and MANAGER users. The backend reads `.env` from the project root or from
`backend/` on start-up. **Never commit `.env`.**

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
- [Database ER diagram](database/er.mmd)
