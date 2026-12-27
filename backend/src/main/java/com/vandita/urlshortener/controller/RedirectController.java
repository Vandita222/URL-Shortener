package com.vandita.urlshortener.controller;

import com.vandita.urlshortener.service.UrlService;
import java.net.URI;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RestController;

@RestController
public class RedirectController {

    private final UrlService service;

    public RedirectController(UrlService service) {
        this.service = service;
    }

    /**
     * 302 (not 301) so browsers do not cache the redirect and every visit reaches the
     * server, which lets us count clicks.
     */
    @GetMapping("/{code:[A-Za-z0-9_-]{1,30}}")
    public ResponseEntity<Void> redirect(@PathVariable String code) {
        String target = service.resolveAndCount(code);
        return ResponseEntity.status(HttpStatus.FOUND).location(URI.create(target)).build();
    }
}
