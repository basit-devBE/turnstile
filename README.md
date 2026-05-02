# Turnstile

A ticket inventory engine: hosts list experiences with a fixed number of seats, buyers hold seats for a
few minutes and pay, and Turnstile makes sure a drop with five hundred seats sells exactly five hundred,
even when thousands of people ask at once or the process is killed half-way.

The design and the milestones are in [docs/SPEC.md](docs/SPEC.md).

## Requirements

- JDK 21
- Linux or macOS

Nothing else: no Maven or Gradle, no database, no Docker, no network access. The build uses `javac`
and the tests run on a small runner in `src/test/java/turnstile/testkit`.

## Build and test

```bash
./build.sh              # compile, run every test, package build/turnstile.jar
./build.sh test Json    # run only test classes whose name contains "Json"
./build.sh jar          # package without running tests
```

## Run

```bash
java -jar build/turnstile.jar serve
curl localhost:8080/health
```

Settings come from defaults, then `turnstile.properties` (or the file in `TURNSTILE_CONFIG`), then
`TURNSTILE_*` environment variables, then `--key=value` flags:

| Setting | Default | |
|---|---|---|
| `http.host` | `127.0.0.1` | Address to listen on |
| `http.port` | `8080` | Port to listen on |
| `data.dir` | `data` | Where the log and snapshots go |
| `hold.ttl.seconds` | `600` | How long a hold lasts before it expires |
| `log.level` | `info` | `debug`, `info`, `warn` or `error` |

`java -jar build/turnstile.jar config` prints the settings in effect.

## Layout

| Package | |
|---|---|
| `turnstile.config` | Settings |
| `turnstile.http` | Router, request and response types, the server |
| `turnstile.json` | JSON parser and writer |
| `turnstile.log` | Key-value logger |
| `turnstile.money` | Prices as `long` pesewas |
| `turnstile.time` | A manual clock for tests, id and code generation |

## Status

The foundations are in place: build, tests, settings, logging, JSON and the HTTP server with a health
check. Milestone 1 of the spec (the inventory model and holds) is next.
