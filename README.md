# Rate limiter API

A small Java and Spring Boot service that answers one question: may this request go through?
Every request must fit both the user's limit on that path and the tenant's shared limit.
An allowed request spends one slot from each quota. A rejected request spends neither.
If both quotas are empty, `Retry-After` reflects the longer wait, rounded up to whole seconds.

## Run it
```bash
./mvnw verify            # build and run the tests
./mvnw spring-boot:run   # start on http://localhost:8080
```

```bash
curl -i -X POST localhost:8080/api/v1/rate-limit/check \
  -H 'Content-Type: application/json' \
  -d '{"tenantId":"acme","userId":"ana","path":"/login"}'
```

The sixth call within a minute returns `429 Too Many Requests` with a `Retry-After` header, because `/login` allows 5 a minute.

With Docker: `docker build -t rate-limiter-api . && docker run -p 8080:8080 rate-limiter-api`

## Algorithms
Set `ratelimiter.algorithm` in `application.yml`.

| Algorithm | Good at | Cost |
|---|---|---|
| `TOKEN_BUCKET` | Smooth refill, allows short bursts | Can pass up to twice the limit in one window: a full bucket plus the refill |
| `FIXED_WINDOW` | Simple, one counter | Double burst at a window edge |
| `SLIDING_WINDOW_LOG` | Exact | Stores a timestamp per allowed request |

## Known limits
- Counts live in memory, so each running copy of the service has its own limits. Sharing them needs a store such as Redis.
- Limiters for inactive users are never removed, so memory grows with the number of users and paths.
- The API has no authentication, so it is not ready for the public internet.
