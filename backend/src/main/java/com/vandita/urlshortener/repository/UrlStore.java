package com.vandita.urlshortener.repository;

import com.vandita.urlshortener.model.UrlMapping;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import org.springframework.stereotype.Repository;

/**
 * Thread-safe in-memory storage. Data is lost when the application stops.
 */
@Repository
public class UrlStore {

    private final ConcurrentHashMap<String, UrlMapping> byCode = new ConcurrentHashMap<>();

    /**
     * Atomically stores the mapping only if the code is free.
     *
     * @return true if stored, false if the code was already taken
     */
    public boolean saveIfAbsent(UrlMapping mapping) {
        return byCode.putIfAbsent(mapping.getShortCode(), mapping) == null;
    }

    public Optional<UrlMapping> findByCode(String code) {
        return Optional.ofNullable(byCode.get(code));
    }

    public List<UrlMapping> findAllNewestFirst() {
        return byCode.values().stream()
                .sorted(Comparator.comparing(UrlMapping::getCreatedAt).reversed())
                .toList();
    }
}
