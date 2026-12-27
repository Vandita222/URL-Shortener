package com.vandita.urlshortener.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.vandita.urlshortener.exception.AliasAlreadyExistsException;
import com.vandita.urlshortener.exception.InvalidUrlException;
import com.vandita.urlshortener.exception.UrlNotFoundException;
import com.vandita.urlshortener.model.UrlMapping;
import com.vandita.urlshortener.repository.UrlStore;
import java.util.List;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.ArrayList;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class UrlServiceTest {

    private UrlService service;

    @BeforeEach
    void setUp() {
        service = new UrlService(new UrlStore());
    }

    @Test
    void createsShortCodeAndResolvesIt() {
        UrlMapping m = service.create("https://example.com/page", null);
        assertTrue(m.getShortCode().length() >= 4);
        assertEquals("https://example.com/page", service.resolveAndCount(m.getShortCode()));
    }

    @Test
    void customAliasIsUsedAndDuplicateIsRejected() {
        service.create("https://example.com", "my-link");
        assertThrows(AliasAlreadyExistsException.class,
                () -> service.create("https://other.com", "my-link"));
    }

    @Test
    void rejectsBadUrls() {
        assertThrows(InvalidUrlException.class, () -> service.create("ftp://example.com", null));
        assertThrows(InvalidUrlException.class, () -> service.create("not a url", null));
        assertThrows(InvalidUrlException.class, () -> service.create("https://", null));
        assertThrows(InvalidUrlException.class, () -> service.create("  ", null));
    }

    @Test
    void unknownCodeThrowsNotFound() {
        assertThrows(UrlNotFoundException.class, () -> service.resolveAndCount("nope"));
    }

    @Test
    void generatedCodeSkipsCustomAliasCollision() {
        // Register the exact code the generator would produce next, as a custom alias.
        String nextGenerated = com.vandita.urlshortener.util.Base62.encode(1_000_001L);
        service.create("https://a.com", nextGenerated);
        UrlMapping m = service.create("https://b.com", null);
        assertTrue(!m.getShortCode().equals(nextGenerated));
        assertEquals("https://b.com", service.resolveAndCount(m.getShortCode()));
    }

    @Test
    void concurrentCreatesProduceUniqueCodesAndExactClickCounts() throws Exception {
        int threads = 16;
        int perThread = 500;
        ExecutorService pool = Executors.newFixedThreadPool(threads);
        Set<String> codes = ConcurrentHashMap.newKeySet();

        List<Future<?>> futures = new ArrayList<>();
        for (int t = 0; t < threads; t++) {
            futures.add(pool.submit(() -> {
                for (int i = 0; i < perThread; i++) {
                    codes.add(service.create("https://example.com/" + i, null).getShortCode());
                }
            }));
        }
        for (Future<?> f : futures) {
            f.get();
        }
        assertEquals(threads * perThread, codes.size());

        String code = codes.iterator().next();
        futures.clear();
        for (int t = 0; t < threads; t++) {
            futures.add(pool.submit(() -> {
                for (int i = 0; i < perThread; i++) {
                    service.resolveAndCount(code);
                }
            }));
        }
        for (Future<?> f : futures) {
            f.get();
        }
        pool.shutdown();
        pool.awaitTermination(5, TimeUnit.SECONDS);
        assertEquals((long) threads * perThread, service.get(code).getClickCount());
    }
}
