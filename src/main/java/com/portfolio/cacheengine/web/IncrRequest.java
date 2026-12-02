package com.portfolio.cacheengine.web;

public record IncrRequest(Long delta) {
    public long resolvedDelta() {
        return delta == null ? 1L : delta;
    }
}
