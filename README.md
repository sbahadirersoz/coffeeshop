# CoffeeShop

[![CI](https://github.com/sbahadirersoz/coffeeshop/actions/workflows/ci.yml/badge.svg)](https://github.com/sbahadirersoz/coffeeshop/actions/workflows/ci.yml)

A coffee shop backend built as Spring Boot microservices, one service at a time. Staff (waiters, kitchen, admins) use it to take orders and run the kitchen. There is no public sign-up: an admin creates staff accounts.

**Stack:** Java 25, Spring Boot 4.1, Spring Security (OAuth2 resource server), PostgreSQL 17, Flyway, JUnit 5, Mockito, Testcontainers, GitHub Actions.

## Services

| Service | Status | Responsibility |
|---|---|---|
| `auth-service` | ✅ done | Staff users, login, RS256 JWT, public key (JWKS) |
| `order-service` | planned | Waiters create and cancel orders |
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
   ```

   `docker compose up` creates both databases the first time it runs. If you already have the volume from an older version, run `docker compose down -v` once.

2. Start PostgreSQL and the service:

   ```bash
   docker compose up -d
   ./mvnw -q install -DskipTests
   ./mvnw -pl auth-service spring-boot:run
   ```

   Flyway creates the tables and `AdminSeeder` creates the first admin from `ADMIN_USERNAME` / `ADMIN_PASSWORD`.

3. Try the API with `auth-service/auth.http` in IntelliJ: put the admin credentials in `auth-service/http-client.private.env.json` (git-ignored), pick the `local` environment, and run the requests in order.

## Tests

```bash
./mvnw verify
```

- **Domain and use cases:** plain JUnit and Mockito, no Spring.
- **Repository and API:** `@SpringBootTest` / `@DataJpaTest` against a real PostgreSQL 17 started by Testcontainers (Docker required).
- **CI:** every pull request runs `./mvnw -B verify` on JDK 25.
