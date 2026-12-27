package com.vandita.urlshortener.controller;

import com.vandita.urlshortener.dto.CreateUrlRequest;
import com.vandita.urlshortener.dto.UrlResponse;
import com.vandita.urlshortener.model.UrlMapping;
import com.vandita.urlshortener.service.UrlService;
import jakarta.validation.Valid;
import java.net.URI;
import java.util.List;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/urls")
public class UrlController {

    private final UrlService service;
    private final String baseUrl;

    public UrlController(UrlService service, @Value("${app.base-url}") String baseUrl) {
        this.service = service;
        this.baseUrl = baseUrl.endsWith("/") ? baseUrl.substring(0, baseUrl.length() - 1) : baseUrl;
    }

    @PostMapping
    public ResponseEntity<UrlResponse> create(@Valid @RequestBody CreateUrlRequest request) {
        UrlMapping mapping = service.create(request.url(), request.customAlias());
        UrlResponse body = UrlResponse.from(mapping, baseUrl);
        return ResponseEntity.status(HttpStatus.CREATED)
                .location(URI.create(baseUrl + "/api/urls/" + mapping.getShortCode()))
                .body(body);
    }

    @GetMapping
    public List<UrlResponse> list() {
        return service.list().stream().map(m -> UrlResponse.from(m, baseUrl)).toList();
    }

    @GetMapping("/{code}")
    public UrlResponse details(@PathVariable String code) {
        return UrlResponse.from(service.get(code), baseUrl);
    }
}
