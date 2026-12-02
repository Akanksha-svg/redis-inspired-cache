# Redis-Inspired Cache Engine

An in-memory key-value cache engine built with **Java 21** and **Spring Boot 4**, featuring **LRU eviction**, **lazy + active TTL expiration**, **atomic counters (`INCR`)**, **hash fields (`HSET`/`HGET`)**, **thread-safe locking**, and **Actuator/Micrometer metrics**.

## Endpoints
- `PUT /api/v1/cache/{key}` — Set a string value with optional `ttlSeconds`
- `GET /api/v1/cache/{key}` — Get value & remaining TTL (checks lazy expiration and promotes entry for LRU)
- `DELETE /api/v1/cache/{key}` — Delete a key
- `POST /api/v1/cache/{key}/incr` — Atomically increment/decrement an integer counter
- `PUT /api/v1/cache/{key}/expire` — Set or update TTL in seconds
- `PUT /api/v1/cache/{key}/hash/{field}` & `GET /api/v1/cache/{key}/hash/{field}` — Hash field operations
- `GET /api/v1/cache/stats` — View hits, misses, evictions, expirations, and current size

## Run Locally
```bash
mvn spring-boot:run
mvn test
```
