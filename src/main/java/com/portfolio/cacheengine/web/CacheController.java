package com.portfolio.cacheengine.web;

import com.portfolio.cacheengine.core.CacheStatsSnapshot;
import com.portfolio.cacheengine.core.CacheStore;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/cache")
public class CacheController {

    private final CacheStore cacheStore;

    public CacheController(CacheStore cacheStore) {
        this.cacheStore = cacheStore;
    }

    @PutMapping("/{key}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void set(@PathVariable String key, @Valid @RequestBody SetValueRequest request) {
        cacheStore.setString(key, request.value(), request.ttlSeconds());
    }

    @GetMapping("/{key}")
    public ResponseEntity<CacheValueResponse> get(@PathVariable String key) {
        return cacheStore.getString(key)
                .map(val -> ResponseEntity.ok(new CacheValueResponse(
                        key,
                        val,
                        cacheStore.ttlSeconds(key).orElse(null)
                )))
                .orElseGet(() -> ResponseEntity.notFound().build());
    }

    @DeleteMapping("/{key}")
    public ResponseEntity<Void> delete(@PathVariable String key) {
        return cacheStore.delete(key)
                ? ResponseEntity.noContent().build()
                : ResponseEntity.notFound().build();
    }

    @PostMapping("/{key}/incr")
    public CacheValueResponse incr(@PathVariable String key, @RequestBody(required = false) IncrRequest request) {
        long delta = request == null ? 1L : request.resolvedDelta();
        long updated = cacheStore.incrementBy(key, delta);
        return new CacheValueResponse(key, Long.toString(updated), cacheStore.ttlSeconds(key).orElse(null));
    }

    @PutMapping("/{key}/expire")
    public ResponseEntity<Void> expire(@PathVariable String key, @Valid @RequestBody ExpireRequest request) {
        return cacheStore.expire(key, request.ttlSeconds())
                ? ResponseEntity.noContent().build()
                : ResponseEntity.notFound().build();
    }

    @PutMapping("/{key}/hash/{field}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void hset(
            @PathVariable String key,
            @PathVariable String field,
            @Valid @RequestBody SetValueRequest request
    ) {
        cacheStore.hset(key, field, request.value(), request.ttlSeconds());
    }

    @GetMapping("/{key}/hash/{field}")
    public ResponseEntity<CacheValueResponse> hget(@PathVariable String key, @PathVariable String field) {
        return cacheStore.hget(key, field)
                .map(val -> ResponseEntity.ok(new CacheValueResponse(
                        key + ":" + field,
                        val,
                        cacheStore.ttlSeconds(key).orElse(null)
                )))
                .orElseGet(() -> ResponseEntity.notFound().build());
    }

    @GetMapping("/stats")
    public CacheStatsSnapshot stats() {
        return cacheStore.stats();
    }

    @ExceptionHandler(IllegalArgumentException.class)
    public ProblemDetail handleBadRequest(IllegalArgumentException ex) {
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(HttpStatus.BAD_REQUEST, ex.getMessage());
        problem.setTitle("Invalid Cache Operation");
        return problem;
    }

    @ExceptionHandler(IllegalStateException.class)
    public ProblemDetail handleWrongType(IllegalStateException ex) {
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(HttpStatus.CONFLICT, ex.getMessage());
        problem.setTitle("Wrong Key Type");
        return problem;
    }
}
