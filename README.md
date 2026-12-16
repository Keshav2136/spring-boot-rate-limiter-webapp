# Rate Limiter (Web + API)

Token-bucket rate limiter service. Each key (user id, API key, IP, route, ...)
gets its own bucket that refills continuously at `limit / windowSeconds`
tokens per second, so bursts up to the limit are allowed and then requests
are rejected with HTTP 429 plus a `Retry-After` header.

## Run
Requires Java 21 and Maven.

```bash
mvn spring-boot:run
# listens on http://localhost:8086
```

Defaults (configurable in `application.properties`): 5 requests per 60 seconds.

## Web UI
Thymeleaf dashboard at `GET /`: tracked-key count, a check form that
consumes one token (optional per-key limit/window), a status peek
that consumes nothing, and a reset form; the latest decision is
shown in a table. It uses the same in-memory `RateLimitService` as
the REST API (in-memory on purpose, see Postgres section). Run `mvn spring-boot:run`, then open
http://localhost:8086/ in a browser. Like the API, the web UI has
no auth and buckets reset on restart (see limits below).

## Endpoints
| Method | Path | Description |
| --- | --- | --- |
| GET | `/healthz` | Health check and tracked key count |
| POST | `/api/rate-limit/check` | Consume one token for a key |
| GET | `/api/rate-limit/status/{key}` | Peek at a bucket without consuming |
| DELETE | `/api/rate-limit/{key}` | Reset a bucket |

```bash
curl -X POST localhost:8086/api/rate-limit/check \
  -H 'Content-Type: application/json' \
  -d '{"key":"user-42","limit":3,"windowSeconds":60}'
# {"key":"user-42","allowed":true,"limit":3,"windowSeconds":60,"remaining":2,"retryAfterMillis":0}
```

Responses include `X-RateLimit-Limit`, `X-RateLimit-Remaining` and
`Retry-After` headers. Changing `limit`/`windowSeconds` for an existing key
recreates its bucket with the new settings.

## Tests
```bash
mvn test
```

## Notes / limits
In-memory and single-instance by design: buckets live in a
`ConcurrentHashMap` and reset on restart. For multiple instances, move the
bucket state to Redis (e.g. a Lua token-bucket script) so limits are shared.
Optional API-key auth for `/api/**` is available (below); for real users
put it behind your gateway or add JWT validation (below).

## PostgreSQL / Supabase (optional stub, honestly)

Rate-limit buckets stay in memory on purpose: token buckets refill continuously and are checked on every request; putting a relational database on that hot path adds latency and contention for state that is meant to be ephemeral. The right shared
store when this must span instances or survive restarts is Redis (e.g. a Lua token-bucket script, so the refill-and-consume step is atomic across instances),
not PostgreSQL.

What is included, and what is not: `docker-compose.yml` has a Postgres
service behind the Compose `postgres` profile
(`docker compose --profile postgres up -d postgres`, localhost:15435,
db `rate_limiter`), and `application-postgres.properties` documents the
`SPRING_DATASOURCE_URL` / `SPRING_DATASOURCE_USERNAME` /
`SPRING_DATASOURCE_PASSWORD` env names. That is a config stub for a
possible future feature (e.g. persisting configuration or an audit
log); no code reads it today, activating the profile persists
nothing, and `mvn test` / the default run need no database. Supabase
would slot into that future feature the same way as any hosted
Postgres: convert its `DATABASE_URL`
(`postgresql://postgres.<project-ref>:<password>@aws-0-<region>.pooler.supabase.com:6543/postgres`)
to a JDBC URL
(`jdbc:postgresql://aws-0-<region>.pooler.supabase.com:6543/postgres?sslmode=require&prepareThreshold=0`,
username `postgres.<project-ref>`; 6543 is the transaction pooler,
hence `prepareThreshold=0`). Do not read that as current support.

## Optional API-key auth / JWT

Auth is off by default. Set `API_KEY` in the environment and every
`/api/**` request must then send header `X-API-Key: <value>`
(constant-time comparison in `ApiKeyAuthFilter`; missing/wrong key
gets `401`). Unset/blank `API_KEY` disables the check, which is how
local runs and tests work with no secret in the repo. Scope is honest:
`/healthz` and the Thymeleaf dashboard are not covered (a browser
cannot attach the header), so do not expose the dashboard publicly
without real auth in front of it.

JWT is not implemented here; an API key identifies a caller, not a
user. To add user auth, add
`spring-boot-starter-oauth2-resource-server`, set
`spring.security.oauth2.resourceserver.jwt.issuer-uri` from the
environment (for Supabase Auth:
`https://<project-ref>.supabase.co/auth/v1`, which publishes JWKS for
signature validation), require a valid `Authorization: Bearer <jwt>`
on `/api/**`, and authorize on its claims (`sub`, `aud`, `exp`, role).
Never validate tokens with the Supabase `service_role` key in app
code, and never ship that key to a client.
