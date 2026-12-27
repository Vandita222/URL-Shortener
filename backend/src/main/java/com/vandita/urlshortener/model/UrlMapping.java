package com.vandita.urlshortener.model;

import java.time.Instant;
import java.util.concurrent.atomic.AtomicLong;

/**
 * One short link. Everything is immutable except the click counter,
 * which is an AtomicLong so concurrent redirects never lose an increment.
 */
public final class UrlMapping {

    private final String shortCode;
    private final String originalUrl;
    private final Instant createdAt;
    private final AtomicLong clickCount = new AtomicLong();

    public UrlMapping(String shortCode, String originalUrl, Instant createdAt) {
        this.shortCode = shortCode;
        this.originalUrl = originalUrl;
        this.createdAt = createdAt;
    }

    public String getShortCode() {
        return shortCode;
    }

    public String getOriginalUrl() {
        return originalUrl;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public long getClickCount() {
        return clickCount.get();
    }

    public void recordClick() {
        clickCount.incrementAndGet();
    }
}
