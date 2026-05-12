# Turnstile

A ticket inventory engine. Hosts list experiences with a fixed number of seats, buyers hold seats for a
few minutes and pay, and Turnstile makes sure a drop with five hundred seats sells exactly five hundred,
even when thousands of people ask at once or the process is killed half-way.

The full design is in [docs/SPEC.md](docs/SPEC.md).

## Requirements

- JDK 21
- Linux or macOS

The build uses `javac`, and the tests run on a small runner in `src/test/java/turnstile/testkit`.

## Build and test

```bash
./build.sh              # compile and run every test
./build.sh test Http    # run only test classes whose name contains "Http"
./build.sh clean
```

## What works today

- `./build.sh` and a small test runner in `src/test/java/turnstile/testkit`.
- An HTTP server on virtual threads with a router, path parameters and JSON errors:
  `{"error": "code", "message": "..."}`. Unknown paths answer `404`, wrong methods `405` with an
  `Allow` header, and handler failures `500` without leaking details.
- A key-value logger with levels.
- Money as `long` pesewas.

## Roadmap

Everything below is still to build, in this order. Each step is done when `./build.sh` passes with
tests for it. The rules each step must keep are in [docs/SPEC.md](docs/SPEC.md#1-rules-that-must-always-hold).

### 0. Foundations
- Settings: defaults, then `turnstile.properties` (or the file named in `TURNSTILE_CONFIG`), then
  `TURNSTILE_*` environment variables, then `--key=value` flags. A `config` command prints them with the
  secret hidden.
- A strict JSON parser and writer, used by the HTTP layer for request and response bodies.
- A manual clock for tests, plus id and check-in code generation.
- A CLI with `serve`, `config` and `version`, and `GET /health`.

### 1. Accounts
- Passwords stored as salted PBKDF2-SHA256, re-hashed on login when the iteration count changes.
- `POST /auth/register`: email (trimmed, lower-cased, unique), password (10 to 128 characters), name,
  role `BUYER` or `HOST`.
- `POST /auth/login`: HS256 access tokens with the user id, role and expiry. A wrong password and an
  unknown email give the same `401` and do the same hashing work.
- `GET /me` for the signed-in user.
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
| `turnstile.http` | Router, request and response types, the server |
| `turnstile.log` | Key-value logger |
| `turnstile.money` | Prices as `long` pesewas |
