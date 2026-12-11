# CoffeeShop

[![CI](https://github.com/sbahadirersoz/coffeeshop/actions/workflows/ci.yml/badge.svg)](https://github.com/sbahadirersoz/coffeeshop/actions/workflows/ci.yml)

A coffee shop backend built as Spring Boot microservices, one service at a time. Staff (waiters, kitchen, admins) use it to take orders and run the kitchen. There is no public sign-up: an admin creates staff accounts.

**Stack:** Java 25, Spring Boot 4.1, Spring Security (OAuth2 resource server), PostgreSQL 17, Flyway, JUnit 5, Mockito, Testcontainers, GitHub Actions.

## Services

| Service | Status | Responsibility |
|---|---|---|
| `auth-service` | ✅ done | Staff users, login, RS256 JWT, public key (JWKS) |
| `order-service` | ✅ done | Waiters place and cancel orders, staff read them |
| `gateway` | planned | Single entry point, token check at the edge |
| `kitchen-service` | planned | Kitchen receives orders over RabbitMQ |
| `common-shared` | ✅ | `Result` / `ErrorDetails` types shared by services |

## auth-service

### Endpoints

| Method | Path | Access | Result |
|---|---|---|---|
| `POST` | `/api/v1/auth/login` | public | `200` `{ accessToken, expInSec }`, `401` on any failure |
| `POST` | `/api/v1/auth/users` | `admin:manage-users` | `201` created user, `409` username taken, `400` invalid input |
| `GET` | `/.well-known/jwks.json` | public | RSA public key for verifying tokens |

Errors are [RFC 9457](https://www.rfc-editor.org/rfc/rfc9457) Problem Details with a stable `code` the client can switch on:

```json
{ "status": 401, "title": "Unauthorized", "detail": "Bad Credentials", "code": "Auth.Credentials.BadCredentials" }
```

### Roles and permissions

Tokens carry **permissions**, not roles, so other services check what a user may do rather than who they are.

| Role | Permissions |
|---|---|
| `WAITER` | `order:create`, `order:cancel`, `kitchen:view` |
| `KITCHEN_STAFF` | `kitchen:view`, `kitchen:update-status` |
| `ADMIN` | all of the above + `user:profile-update`, `admin:manage-users` |

### How a request is checked

```mermaid
sequenceDiagram
    participant C as Client
    participant F as Security filter
    participant A as AuthController
    participant U as Use case
    C->>A: POST /login (permitAll)
    A->>U: LoginCommandUseCase
    U-->>A: Result (token or BAD_CREDENTIALS)
    A-->>C: 200 token / 401 ProblemDetail
    C->>F: POST /users + Bearer token
    F->>F: verify RS256 signature, read "permissions"
    F-->>C: 401 no/invalid token, 403 missing admin:manage-users
    F->>A: allowed
    A->>U: CreateStaffUserUseCase
    A-->>C: 201 / 409 / 400
```

### Token

RS256 JWT, valid for 15 minutes:

```json
{ "iss": "coffeeshop-auth", "sub": "<user id>", "username": "waiter01",
  "permissions": ["order:create", "order:cancel", "kitchen:view"], "iat": 0, "exp": 900 }
```

The token is signed, not encrypted: anyone can read it, nobody can change it. Only auth-service holds the private key; other services verify with the public key from `/.well-known/jwks.json`.

### Design

The code follows a hexagonal (ports and adapters) layout:

```
domain/          UserAggregate, value objects (Username, Password, RoleType), errors. No Spring.
application/     Use cases (commands/login, commands/createstaff) and ports (PasswordHasher, TokenIssuer)
infrastructure/  Adapters: JPA repository, BCrypt, JWT issuer, web controllers, security config, seeder
```

Decisions:

- **RS256 instead of HS256.** With a shared secret every service that verifies a token could also mint one. With a key pair only auth-service can sign.
- **Use cases return `Result`, not exceptions.** Expected failures (wrong password, taken username) are values; `ErrorMapping` turns their `code` into an HTTP status in one table.
- **Same 401 for every login failure.** Unknown user, wrong password, malformed username and inactive account look identical, so the API does not reveal which usernames exist.
- **Admin seeding through the use case.** `AdminSeeder` runs after startup and calls `CreateStaffUserUseCase`, so the first admin goes through the same validation and hashing as every other user. It does nothing if an admin already exists.

### Known limits

- The RSA key is generated at startup, so a restart invalidates issued tokens. It should be loaded from a secret before deployment.
- An unknown username skips the BCrypt check, so response time can hint whether a username exists.
- Two simultaneous requests creating the same username: the database unique constraint stops the second one, but it returns 500 instead of 409.
- Username: 6 to 12 characters. Password: 8 to 64 characters and at most 72 bytes (BCrypt limit).

## order-service

### Endpoints

All endpoints need a token from auth-service.

| Method | Path | Access | Result |
|---|---|---|---|
| `POST` | `/api/v1/orders` | `order:create` | `201` `{ id, status, total }`, `400` invalid table, empty items or unknown menu item |
| `POST` | `/api/v1/orders/{id}/cancel` | `order:cancel` | `204`, `404` unknown order, `409` order is no longer `PLACED` or changed by another request |
| `GET` | `/api/v1/orders/{id}` | any staff | `200` order with lines and total, `404` unknown order |

The client sends only the table and the items:

```json
{ "tableNo": 5, "items": [{ "menuItemId": "00000000-0000-0000-0000-000000000001", "quantity": 2 }] }
```

### Order lifecycle

```mermaid
stateDiagram-v2
    [*] --> PLACED
    PLACED --> PREPARING
    PREPARING --> READY
    READY --> PAID
    PLACED --> CANCELLED
```

Only a `PLACED` order can be cancelled; once the kitchen starts it, cancel returns `409 Order.Status.Invalid`. The kitchen transitions exist in the domain and get endpoints with kitchen-service.

### Design

Same hexagonal layout as auth-service, with commands and queries split:

```
domain/          OrderAggregate, OrderLine, OrderStatus, errors. No Spring.
application/     commands/placeorder, commands/cancelorder, queries/getorder, ports (MenuCatalog)
infrastructure/  JPA adapters, web (controller, ErrorMapping), security config
```

Decisions:

- **No call to auth-service per request.** order-service fetches auth's public key from the JWKS URL, caches it, and verifies every token signature itself.
- **The waiter comes from the token, not the body.** `waiterId` is the token's `sub`, `waiterUsername` its `username` claim. A `waiterUsername` in the request body is ignored.
- **Name and price come from the menu, not the client.** The client sends `menuItemId` and `quantity`; the use case looks up the menu item and copies name and price into the order line, so a later menu price change does not change old orders.
- **Optimistic locking with `@Version`.** `@Transactional` sits on the use case, so loading and saving the order happen in one transaction. The save runs `UPDATE ... WHERE version = ?`; if another request changed the order in between, no row matches and the API returns `409 Order.ConcurrentUpdate` instead of silently overwriting.
- **Result for expected failures, exception for concurrency.** Use cases return `Result`, so `ErrorMapping` maps each error code to an HTTP status. The concurrency conflict is thrown at commit, after the use case has returned, so the use case cannot turn it into a `Result`; `@ExceptionHandler` turns it into `409`.

### Known limits

- The lost-update case is tested with a mocked exception in the API test; no test sends two real requests at the same time yet.
- A malformed order id in the path (not a UUID) and bean validation failures return Spring's default `400` body without a `code`.
- Tables are numbered 1 to 34; the menu is seeded by Flyway and has no endpoint yet.
- `smoke.sh` needs both services running, so CI does not run it.

## Running locally

Requirements: JDK 25, Docker.

1. Create `.env` in the repository root:

   ```properties
   AUTH_DB_HOST=localhost
   AUTH_DB_PORT=5432
   AUTH_DB_NAME=coffeeshop_auth
   AUTH_DB_USERNAME=postgres
   AUTH_DB_PASSWORD=<choose one>
   ADMIN_USERNAME=<6-12 chars>
   ADMIN_PASSWORD=<8-64 chars>
   # order-service uses the same Postgres container, so the same user and password
   ORDER_DB_HOST=localhost
   ORDER_DB_PORT=5432
   ORDER_DB_NAME=coffeeshop_order
   ORDER_DB_USERNAME=postgres
   ORDER_DB_PASSWORD=<same as AUTH_DB_PASSWORD>
   # kitchen-service uses the same Postgres container, so the same user and password
   KITCHEN_DB_HOST=localhost
   KITCHEN_DB_PORT=5432
   KITCHEN_DB_NAME=coffeeshop_kitchen
   KITCHEN_DB_USERNAME=postgres
   KITCHEN_DB_PASSWORD=<same as AUTH_DB_PASSWORD>
   # rabbitmq configurations
   RABBITMQ_USER=<choose one>
   RABBITMQ_PASSWORD=<choose one>
   ```

   `docker compose up` creates the databases for all three services and starts RabbitMQ (console: http://localhost:15672). If you already have the volume from an older version, run `docker compose down -v`   once.

2. Start PostgreSQL and the service:

   ```bash
   docker compose up -d
   ./mvnw -q install -DskipTests
   ./mvnw -pl auth-service spring-boot:run
   ```

   Flyway creates the tables and `AdminSeeder` creates the first admin from `ADMIN_USERNAME` / `ADMIN_PASSWORD`.

3. Try the API with `auth-service/auth.http` in IntelliJ: put the admin credentials in `auth-service/http-client.private.env.json` (git-ignored), pick the `local` environment, and run the requests in order.

4. Start order-service in a second terminal and run the end-to-end check from the repository root (Git Bash on Windows):

   ```bash
   ./mvnw -pl order-service spring-boot:run
   bash order-service/smoke.sh
   ```

   The script logs in through auth-service, places, reads and cancels an order, and checks every status code, the total, and that the waiter name comes from the token. It prints `all checks passed` or stops at the first failure.

## Tests

```bash
./mvnw verify
```

- **Domain and use cases:** plain JUnit and Mockito, no Spring.
- **Repository:** `@DataJpaTest` against a real PostgreSQL 17 started by Testcontainers (Docker required).
- **API:** auth-service uses `@SpringBootTest` with Testcontainers; order-service uses `@WebMvcTest` with mocked use cases and test tokens, so security rules and error mapping are checked without a database.
- **End-to-end:** `order-service/smoke.sh` against the running services (manual).
- **CI:** every pull request runs `./mvnw -B verify` on JDK 25.
