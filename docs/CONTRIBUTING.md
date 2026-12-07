# Contributing

## Workflow

1. Update `master` and branch from it (or from the branch you build on):
   ```powershell
   git switch master
   git pull
   git switch -c feat/pos-split-bill
   ```
2. Commit in small, focused steps (see [Commit messages](#commit-messages)).
3. Before pushing, run the checks in [Before you open a pull request](#before-you-open-a-pull-request).
4. Open a pull request into `master`. One feature or fix per PR; CI must be green and one teammate approves.
5. Squash or merge after approval; delete the branch.

When a feature depends on another unmerged branch, branch from that branch and open the PRs in order
(merge the base PR first, or point the second PR's base at the first branch).

### Branch names

`<type>/<short-kebab-description>`

| Prefix | Use for |
|---|---|
| `feat/` | New feature |
| `fix/` | Bug fix |
| `chore/` | Tooling, config, database dumps, dependencies |
| `docs/` | Documentation only |
| `refactor/` | Code change with no behaviour change |
| `test/` | Tests only |

### Commit messages

[Conventional Commits](https://www.conventionalcommits.org): `type(scope): summary`

```
feat(pos): cancel orders the kitchen has not started
fix(booking): return 409 when a time slot is full
chore(db): add clean schema and seed-data dumps from Neon
```

- **type:** `feat`, `fix`, `perf`, `refactor`, `test`, `docs`, `chore`
- **scope:** the module — `auth`, `menu`, `cart`, `booking`, `pos`, `kitchen`, `inventory`, `dashboard`, `admin`, `db`, `deploy`, `frontend`
- Summary in the imperative, lower case, no full stop, under ~72 characters.
- Add a body when the *why* is not obvious from the diff.

## Before you open a pull request

```powershell
cd frontend; npm run lint; npm run build
cd ..\backend; .\mvnw test
```

- CI runs only the frontend lint/build and the Docker build; **backend tests run locally only**
  (they need the database from `.env`).
- If you changed SQL, apply it to a fresh database (see [DEPLOYMENT.md](DEPLOYMENT.md)) and update
  `database/schema.sql` and, when tables or relationships changed, `database/er.mmd`.
- If you added or changed an endpoint: give it `@Operation(summary = …)`, declare the error codes it
  can return with `@ApiResponse`, and **also declare its success code** (`200`/`201`); once any
  `@ApiResponse` is present, springdoc no longer adds the success response with its schema. Public endpoints get
  `@SecurityRequirements`. Check the result at `/swagger-ui.html`, and update [API.md](API.md) if the overview changed.

## Never commit

- `.env` or any real credential, token or connection string (use `.env.example` with placeholders)
- `target/`, `node_modules/`, IDE folders
- Personal notes and prompt files — keep them out of git with `.git/info/exclude`

If a secret is committed by accident, **rotate it first**, then remove it from history.

## Backend standards (Spring Boot, Java 25)

**Structure.** One package per module under `org.example.backend`
(`auth`, `menu`, `cart`, `booking`, `pos`, `kitchen`, `inventory`, `dashboard`, `admin`, `order`, …).
Larger modules split into `controller/`, `service/`, `dto/`, `entity/`, `repository/`.

**Controllers** are thin: map the route, validate with `@Valid`, read the user from `Authentication`,
call one service method. No SQL or business rules in controllers.

**Services** hold the business rules.
- Constructor injection with `final` fields; no field `@Autowired`.
- `@Transactional` on every method that writes more than one row.
- Side effects that must not happen on rollback (SSE broadcasts, emails) run after commit
  (`TransactionSynchronizationManager`, see `KitchenService`).
- Order status changes go through `order.OrderWorkflow` / `OrderTransitions`, not ad-hoc `UPDATE`s.

**DTOs** are Java `record`s with Bean Validation annotations and a human-readable `message`
on each constraint. Never return JPA entities from controllers.

**Errors.** Throw `ResponseStatusException` with the right status (`400`, `404`, `409` …) and a
message a user can read. `ApiExceptionHandler` turns it into the standard error JSON.

**Data access.** JPA repositories for CRUD-style modules (menu, inventory, users, cart);
`JdbcTemplate` with SQL text blocks for reporting and multi-table workflows (POS, kitchen, dashboard).
Always use `?` parameters — never build SQL by string concatenation with user input.

**Security.** New `/api` routes must be added to the rules in `SecurityConfig` with the narrowest
roles that work, and covered in `SecurityAuthorizationTests`.

**Tests.** JUnit 5 under `backend/src/test/java`, mirroring the main package. Pure logic
(e.g. `OrderTransitions`) gets plain unit tests; endpoints get MockMvc tests.

## Frontend standards (React 19, TypeScript)

- TypeScript everywhere; no `any`. Shared types live in `src/types/`.
- `src/pages/` = one component per route; `src/components/<area>/` = reusable pieces.
- All HTTP calls go through `src/services/*Service.ts` (built on `src/api.ts`), never `fetch` inside components.
- Auth state comes from `AuthProvider` / `auth-context.ts`; cart state from `CartProvider`.
- Function components and hooks only. The React Compiler is enabled, so avoid manual `useMemo`/`useCallback` unless measured.
- Styles: one CSS file per area in `src/styles/`, class names prefixed by area (`pos-…`, `order-…`).
- `npm run lint` must pass with no warnings you added.
- `npm run build` writes into `backend/src/main/resources/static`. Commit the rebuilt bundle only
  when the frontend changed, in the same commit as the source change.

## Database standards

- Tables `snake_case` plural; primary key `id BIGINT GENERATED ALWAYS AS IDENTITY`.
- Every table has `created_at` / `updated_at` (`TIMESTAMPTZ`, maintained by trigger); audited tables also `created_by` / `updated_by`.
- Foreign keys named `fk_<table>_<column>`; every reference column gets a real FK constraint.
- Status columns are `VARCHAR` with a `CHECK` constraint listing the allowed values.
- Money is `NUMERIC(12,2)`, never floating point.
- Soft delete with `deleted_at` where history matters (users, menu items, categories, ingredients, suppliers, tables).
