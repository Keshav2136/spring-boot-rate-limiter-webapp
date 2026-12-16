# Rate Limiter API (Spring Boot)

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
No authentication; put it behind your gateway or add a filter that calls the
service before forwarding requests.
