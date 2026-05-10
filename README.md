# Turnstile

A ticket inventory engine. Hosts list experiences with a fixed number of seats, buyers hold seats for a
few minutes and pay, and Turnstile makes sure a drop with five hundred seats sells exactly five hundred,
even when thousands of people ask at once or the process is killed half-way.

The full design is in [docs/SPEC.md](docs/SPEC.md).

## Requirements

- JDK 21
- Linux or macOS

Nothing else: no Maven or Gradle, no database, no Docker, no GPU, no network access. The build uses
`javac`, and the tests run on a small runner in `src/test/java/turnstile/testkit`.

## Build and test

```bash
./build.sh              # compile, run every test, package build/turnstile.jar
./build.sh test Auth    # run only test classes whose name contains "Auth"
./build.sh jar          # package without running tests
./build.sh clean
```

## Run

```bash
export TURNSTILE_AUTH_SECRET="$(head -c 48 /dev/urandom | base64)"
java -jar build/turnstile.jar serve
```

```bash
curl -s localhost:8080/health

curl -s localhost:8080/auth/register -d '{"email":"ama@example.com","password":"long-enough-pw","name":"Ama","role":"HOST"}'
curl -s localhost:8080/auth/login -d '{"email":"ama@example.com","password":"long-enough-pw"}'
curl -s localhost:8080/me -H "Authorization: Bearer <token>"
```

## Settings

Defaults, then `turnstile.properties` (or the file named in `TURNSTILE_CONFIG`), then `TURNSTILE_*`
environment variables (`TURNSTILE_HTTP_PORT` sets `http.port`), then `--key=value` flags.

| Setting | Default | |
|---|---|---|
| `http.host` | `127.0.0.1` | Address to listen on |
| `http.port` | `8080` | Port to listen on |
| `data.dir` | `data` | Where the log and snapshots will go |
| `hold.ttl.seconds` | `600` | How long a hold lasts |
| `log.level` | `info` | `debug`, `info`, `warn` or `error` |
| `auth.secret` | random per start | Token signing key, at least 32 bytes. Set it, or tokens die on restart |
| `auth.token.ttl.seconds` | `3600` | Access token lifetime |
| `auth.password.iterations` | `210000` | PBKDF2-SHA256 iterations |

`java -jar build/turnstile.jar config` prints the settings in effect, with the secret hidden.

## What works today

### Accounts

| Method | Path | |
|---|---|---|
| `POST` | `/auth/register` | `email`, `password` (10 to 128 characters), `name`, optional `role` (`BUYER` or `HOST`, default `BUYER`). `201` with the user |
| `POST` | `/auth/login` | `email`, `password`. `200` with `token`, `token_type`, `expires_at` |
| `GET` | `/me` | The signed-in user. Needs `Authorization: Bearer <token>` |
| `GET` | `/health` | Liveness and version |

- Emails are trimmed and lower-cased, and unique. Two sign-ups racing for one email create one account.
- Passwords are stored as salted PBKDF2-SHA256. A login re-hashes a password stored with an older
  iteration count.
- A wrong password and an unknown email give the same `401 bad_credentials`, and both do the same
  hashing work, so the response doesn't reveal which emails exist.
- Tokens are HS256 JWTs signed with `auth.secret`, carrying the user id, role and expiry.
- Errors are JSON: `{"error": "code", "message": "..."}`. Codes so far: `invalid_input` (422),
  `email_taken` (409), `bad_credentials`, `token_expired`, `unauthorized` (401), `bad_request` (400).

### Foundations

Build script and test runner, settings, a key-value logger, a strict JSON parser and writer, an HTTP
server on virtual threads with a router and JSON errors, money as `long` pesewas, a manual clock for
tests, and id and check-in code generation.

## Roadmap

Everything below is still to build, in this order. Each step is done when `./build.sh` passes with
tests for it. The rules each step must keep are in [docs/SPEC.md](docs/SPEC.md#1-rules-that-must-always-hold).

### 1. Accounts, finished
- Refresh tokens: an opaque 256-bit value in an `HttpOnly` cookie, stored hashed, 7 days, rotated on
  every use. Reusing an old refresh token revokes the whole session.
- `POST /auth/refresh` and `POST /auth/logout`.
- Login throttling: after 5 failures for one email in 15 minutes, answer `429` until the window passes.
- `POST /me/password` to change a password, revoking every other session.
- Role checks as a reusable guard: hosts manage experiences, buyers hold and buy.

### 2. Experiences and ticket types
- `POST /experiences` (hosts only): title, starts and ends at, per-buyer limit, and ticket types with
  name, price in pesewas, capacity and sale window.
- `POST /experiences/{id}/publish`, `GET /experiences/{id}`, `GET /experiences/{id}/availability`.
- Only the owning host can change or publish an experience; anyone else gets `404`.

### 3. Holds for general admission
- `POST /holds` with an `Idempotency-Key` header: experience on sale, inside the sale window, enough
  seats, buyer under their limit counting live holds and tickets.
- `sold + held + available = capacity` for every ticket type, checked after every change.
- `DELETE /holds/{id}` releases early.

### 4. Expiry
- Holds expire after `hold.ttl.seconds`, decided by the engine clock.
- A sweeper releases expired holds. A hold confirmed one millisecond after expiry is refused.

### 5. Idempotency
- The same key and body return the original response. The same key with a different body is `409`.
- Keys cover holds, confirms and refunds.

### 6. Seated ticket types
- Seats named by row and number (`A-12`).
- Hold exact seats, or ask for the best `n` adjacent seats in one row.
- Two holds can never share a seat.

### 7. Writer thread and group commit
- One thread owns all state. Handlers send it commands and wait for the result.
- 50 threads racing for 100 seats sell exactly 100.

### 8. Storage
- A write-ahead log of events (length, CRC32C, sequence number, payload) in segment files.
- A change is synced before the client hears about it; many commands share one sync.
- Snapshots written to a temporary file, synced and renamed, keeping the previous one.
- Startup loads the newest good snapshot and replays the log after it. A torn record at the very end is
  cut off; a bad record anywhere else stops startup.
- Users and refresh tokens move into the log too, so accounts survive restarts.

### 9. Payments
- `POST /holds/{id}/confirm` with a payment reference turns a hold into an order and tickets.
- A `PaymentGateway` interface with a simulated gateway that can succeed, decline, time out, or succeed
  with its reply lost.
- A lost reply leaves the hold `CONFIRMING` until the gateway is asked again. Never guess.

### 10. Waitlist
- `POST /waitlist` for a ticket type and quantity.
- Released seats go to the oldest entry that fits; entries that don't fit keep their place.

### 11. Refunds, cancellation and check-in
- `POST /orders/{id}/refund`, whole or partial. Refunds never exceed what was paid, and seats return to
  sale unless the experience has started.
- `POST /experiences/{id}/cancel` refunds every order and voids every ticket.
- `POST /checkin` with a ticket's code. A second scan is `409` with the time of the first.

### 12. Proving it
- A crash test: run under load, `kill -9` at random points for 100 rounds, restart, and check every
  rule after each restart.
- A load generator for a popular drop; throughput and latency written to `docs/results.md`.
- A CLI client: `turnstile hold`, `turnstile confirm`, `turnstile availability`.

## Layout

| Package | |
|---|---|
| `turnstile` | `Main` (CLI) and `App` (wiring) |
| `turnstile.auth` | Users, password hashing, tokens, registration and login, their routes |
| `turnstile.config` | Settings |
| `turnstile.http` | Router, request and response types, the server |
| `turnstile.json` | JSON parser and writer |
| `turnstile.log` | Key-value logger |
| `turnstile.money` | Prices as `long` pesewas |
| `turnstile.time` | Manual clock, ids and codes |
