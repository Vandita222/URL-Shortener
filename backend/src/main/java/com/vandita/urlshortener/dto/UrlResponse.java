package com.vandita.urlshortener.dto;

import com.vandita.urlshortener.model.UrlMapping;
import java.time.Instant;

public record UrlResponse(
        String shortCode,
        String shortUrl,
        String originalUrl,
        Instant createdAt,
        long clickCount) {

    public static UrlResponse from(UrlMapping m, String baseUrl) {
        return new UrlResponse(
                m.getShortCode(),
                baseUrl + "/" + m.getShortCode(),
                m.getOriginalUrl(),
                m.getCreatedAt(),
                m.getClickCount());
    }
}
