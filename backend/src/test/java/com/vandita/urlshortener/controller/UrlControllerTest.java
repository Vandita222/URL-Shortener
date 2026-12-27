package com.vandita.urlshortener.controller;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

@SpringBootTest
@AutoConfigureMockMvc
class UrlControllerTest {

    @Autowired
    private MockMvc mvc;

    private void create(String json, int expectedStatus) throws Exception {
        mvc.perform(post("/api/urls").contentType(MediaType.APPLICATION_JSON).content(json))
                .andExpect(status().is(expectedStatus));
    }

    @Test
    void createReturns201WithShortUrl() throws Exception {
        mvc.perform(post("/api/urls").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"url\":\"https://example.com/a\"}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.shortCode").isNotEmpty())
                .andExpect(jsonPath("$.shortUrl").value(org.hamcrest.Matchers.startsWith("http://localhost:8080/")))
                .andExpect(jsonPath("$.clickCount").value(0));
    }

    @Test
    void redirectReturns302AndCountsClick() throws Exception {
        create("{\"url\":\"https://example.com/target\",\"customAlias\":\"go-test\"}", 201);

        mvc.perform(get("/go-test"))
                .andExpect(status().isFound())
                .andExpect(header().string("Location", "https://example.com/target"));

        mvc.perform(get("/api/urls/go-test"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.clickCount").value(1));
    }

    @Test
    void unknownCodeReturns404() throws Exception {
        mvc.perform(get("/zzzzzz")).andExpect(status().isNotFound())
                .andExpect(jsonPath("$.status").value(404));
    }

    @Test
    void invalidInputReturns400() throws Exception {
        create("{\"url\":\"\"}", 400);
        create("{\"url\":\"ftp://x.com\"}", 400);
        create("{\"url\":\"https://x.com\",\"customAlias\":\"a b\"}", 400);
        create("not json", 400);
    }

    @Test
    void duplicateAliasReturns409() throws Exception {
        create("{\"url\":\"https://x.com\",\"customAlias\":\"dup-alias\"}", 201);
        create("{\"url\":\"https://y.com\",\"customAlias\":\"dup-alias\"}", 409);
    }
}
