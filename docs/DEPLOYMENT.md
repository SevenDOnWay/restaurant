# Deployment Guide

The app ships as **one Docker image**: the React frontend is built into the Spring Boot jar's
`static/` folder, so a single container serves both the UI and the `/api` endpoints.
Production runs on **Render** (web service from the `Dockerfile`) with a **Neon** PostgreSQL database.

```
GitHub (master) ──► GitHub Actions CI ──► lint + build frontend, build Docker image
       │
       └──────────► Render ──► builds Dockerfile ──► container on $PORT ──► Neon Postgres
```

## 1. Environment variables

| Variable | Required | Description |
|---|---|---|
| `SPRING_DATASOURCE_URL` | yes | JDBC URL, e.g. `jdbc:postgresql://<host>/neondb?sslmode=require` |
| `SPRING_DATASOURCE_USERNAME` | yes | Database user |
| `SPRING_DATASOURCE_PASSWORD` | yes | Database password |
| `APP_JWT_SECRET` | yes in production | HMAC secret for JWTs, **at least 32 characters**. The built-in default is for development only |
| `APP_API_DOCS_PUBLIC` | no | `false` (default): the API map spec at `/v3/api-docs` is only for logged-in ADMIN and MANAGER users. `true` opens it to everyone; **never in production** |
| `PORT` | no | HTTP port; Render sets it automatically (default `8080`) |
| `JAVA_OPTS` | no | JVM flags; the image defaults to `-XX:+UseContainerSupport -XX:MaxRAMPercentage=75.0` |
| `DATABASE_URL` | no | libpq URL, used only by `psql` for loading the schema; not read by the app |
| `MAIL_ENABLED` | no | `true` to send emails; `false` (default) only logs them. See README > Email notifications |
| `MAIL_HOST`, `MAIL_PORT` | if mail is on | SMTP server, e.g. `smtp.gmail.com` / `587` |
| `MAIL_USERNAME`, `MAIL_PASSWORD` | if mail is on | SMTP login; for Gmail the full address and a 16-letter App password |
| `MAIL_FROM` | no | Sender address (default `no-reply@restaurant.local`); for Gmail the same Gmail address |
| `MAIL_RESTAURANT_NAME` | no | Name shown in emails (default `Happy Bites`) |

Locally these live in `.env` (copy `.env.example`). In production, set them in the hosting
dashboard. `.env` is excluded from git and from the Docker build context.

## 2. Database

Load the schema once into an empty database, then (for demo environments only) the seed data:

```powershell
psql $env:DATABASE_URL -v ON_ERROR_STOP=1 -f database/schema.sql
psql $env:DATABASE_URL -v ON_ERROR_STOP=1 -f database/seed-data.sql
```

- Hibernate runs with `ddl-auto=none`: the app **never changes the schema**. Every schema change is a
  SQL script applied by hand before deploying the code that needs it.
- Neon: use the **direct** (non-pooler) host for `psql` schema loads; the app's HikariCP pool is sized
  for Neon (max 10 connections).
- To refresh `database/schema.sql` from a live database:
  ```powershell
  pg_dump $env:DATABASE_URL --schema-only --schema=public --no-owner --no-privileges -f database/schema.sql
  ```
  (then re-add the file header; see the top of `schema.sql`).

## 3. Build the image

```powershell
docker build -t restaurant .
```

The `Dockerfile` has three stages:

1. `node:22-alpine` — `npm ci` and `npm run build` (output into `backend/src/main/resources/static`)
2. `maven:3.9-eclipse-temurin-25-alpine` — `mvn clean package -DskipTests` (no database at build time)
3. `eclipse-temurin:25-jre-alpine` — runs `app.jar` as a non-root user

Run it:

```powershell
docker run --rm -p 8080:8080 --env-file .env restaurant
```

## 4. Docker Compose

```powershell
docker compose up --build                              # app against the database in .env
docker compose --profile local up --build app-local    # app + local Postgres 18, auto-seeded
docker compose --profile local down -v                 # stop and delete the local database
```

The local database runs `database/schema.sql` and `database/seed-data.sql` the first time its
volume is created. It is exposed on host port `5433`.

## 5. Render

1. **New → Web Service**, connect the GitHub repository, branch `master`.
2. Runtime: **Docker** (Render finds the root `Dockerfile`).
3. Add the environment variables from section 1 (leave `APP_API_DOCS_PUBLIC` unset or `false`).
   Do not set `PORT`; Render provides it.
4. Health check path: `/` (the SPA index page is public).
5. Instance: the JVM flags fit the 512 MB tier.

With auto-deploy on, every push to `master` (normally a merged pull request) builds and deploys.

## 6. Continuous integration

`.github/workflows/ci-cd.yaml` runs on pushes and pull requests to `master`/`main`:

| Job | Steps |
|---|---|
| Frontend (Lint & Build) | `npm ci`, `npm run lint`, `npm run build` (Node 22) |
| Verify Docker Container Build | builds the production image (not pushed) |

Backend tests are not run in CI because they need a database. Run them locally before opening a PR
(`cd backend; .\mvnw test`).

## 7. Release checklist

- [ ] Schema changes applied to the production database **before** deploying
- [ ] `APP_JWT_SECRET` set to a strong, unique value
- [ ] `APP_API_DOCS_PUBLIC` unset or `false`; `/v3/api-docs` returns 401 without a token
- [ ] CI is green on the pull request
- [ ] After deploy: home page loads, login works, `/api/menu` returns data

## Troubleshooting

| Symptom | Cause / fix |
|---|---|
| `Failed to configure a DataSource` | `SPRING_DATASOURCE_*` variables missing |
| App starts locally but `required a bean ... could not be found` after a branch switch | DevTools restarted mid-compile. Stop the app, `.\mvnw clean compile`, start again |
| `401` on every request after deploy | `APP_JWT_SECRET` changed: old tokens are invalid, log in again |
| Render deploy runs out of memory | Lower `MaxRAMPercentage` in `JAVA_OPTS` or use a larger instance |
| Local DB not re-seeded after editing SQL | Init scripts only run on an empty volume: `docker compose --profile local down -v` |
