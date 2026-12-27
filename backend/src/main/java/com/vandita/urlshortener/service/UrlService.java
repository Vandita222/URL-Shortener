package com.vandita.urlshortener.service;

import com.vandita.urlshortener.exception.AliasAlreadyExistsException;
import com.vandita.urlshortener.exception.InvalidUrlException;
import com.vandita.urlshortener.exception.UrlNotFoundException;
import com.vandita.urlshortener.model.UrlMapping;
import com.vandita.urlshortener.repository.UrlStore;
import com.vandita.urlshortener.util.Base62;
import java.net.URI;
import java.net.URISyntaxException;
import java.time.Instant;
import java.util.List;
import java.util.Set;
import java.util.concurrent.atomic.AtomicLong;
import org.springframework.stereotype.Service;

@Service
public class UrlService {

    /** Start the counter high so generated codes are at least 4 characters long. */
    private static final long COUNTER_START = 1_000_000L;
    private static final Set<String> ALLOWED_SCHEMES = Set.of("http", "https");

    private final UrlStore store;
    private final AtomicLong counter = new AtomicLong(COUNTER_START);

    public UrlService(UrlStore store) {
        this.store = store;
    }

    public UrlMapping create(String rawUrl, String customAlias) {
        String url = validateAndNormalize(rawUrl);

        if (customAlias != null && !customAlias.isBlank()) {
            UrlMapping mapping = new UrlMapping(customAlias, url, Instant.now());
            if (!store.saveIfAbsent(mapping)) {
                throw new AliasAlreadyExistsException(customAlias);
            }
            return mapping;
        }

        // A generated code can collide with a custom alias someone registered earlier.
        // saveIfAbsent is atomic, so on collision we simply take the next number.
        while (true) {
            String code = Base62.encode(counter.incrementAndGet());
            UrlMapping mapping = new UrlMapping(code, url, Instant.now());
            if (store.saveIfAbsent(mapping)) {
                return mapping;
            }
        }
    }

    /** Finds the target of a short code and counts the visit. */
    public String resolveAndCount(String code) {
        UrlMapping mapping = store.findByCode(code).orElseThrow(() -> new UrlNotFoundException(code));
        mapping.recordClick();
        return mapping.getOriginalUrl();
    }

    public UrlMapping get(String code) {
        return store.findByCode(code).orElseThrow(() -> new UrlNotFoundException(code));
    }

    public List<UrlMapping> list() {
        return store.findAllNewestFirst();
    }

    private String validateAndNormalize(String rawUrl) {
        if (rawUrl == null || rawUrl.isBlank()) {
            throw new InvalidUrlException("url must not be blank");
        }
        String candidate = rawUrl.trim();
        try {
            URI uri = new URI(candidate);
            String scheme = uri.getScheme();
            if (scheme == null || !ALLOWED_SCHEMES.contains(scheme.toLowerCase())) {
                throw new InvalidUrlException("url must start with http:// or https://");
            }
            if (uri.getHost() == null || uri.getHost().isBlank()) {
                throw new InvalidUrlException("url must contain a host name");
            }
            return candidate;
        } catch (URISyntaxException e) {
            throw new InvalidUrlException("url is not a valid URL");
        }
    }
}
