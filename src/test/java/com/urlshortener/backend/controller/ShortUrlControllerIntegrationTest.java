package com.urlshortener.backend.controller;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.urlshortener.backend.dto.CreateShortUrlRequest;
import com.urlshortener.backend.entity.ShortUrl;
import com.urlshortener.backend.repository.ClickEventRepository;
import com.urlshortener.backend.repository.ShortUrlRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import java.time.LocalDateTime;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class ShortUrlControllerIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private ShortUrlRepository shortUrlRepository;

    @Autowired
    private ClickEventRepository clickEventRepository;

    @BeforeEach
    void setUp() {
        clickEventRepository.deleteAll();
        shortUrlRepository.deleteAll();
    }

    // ── POST /api/v1/urls ───────────────────────────────────────────────────────

    @Test
    void createShortUrl_validRequest_returns201WithShortCode() throws Exception {
        CreateShortUrlRequest request = new CreateShortUrlRequest();
        request.setLongUrl("https://www.google.com");

        mockMvc.perform(post("/api/v1/urls")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.shortCode").exists())
                .andExpect(jsonPath("$.shortCode", hasLength(6)))
                .andExpect(jsonPath("$.longUrl").value("https://www.google.com"))
                .andExpect(jsonPath("$.shortUrl").value(containsString("localhost")))
                .andExpect(jsonPath("$.expiresAt").doesNotExist());
    }

    @Test
    void createShortUrl_withExpiresInDays_setsExpiresAt() throws Exception {
        CreateShortUrlRequest request = new CreateShortUrlRequest();
        request.setLongUrl("https://www.google.com");
        request.setExpiresInDays(7);

        mockMvc.perform(post("/api/v1/urls")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.expiresAt").exists());
    }

    @Test
    void createShortUrl_withCustomAlias_usesAlias() throws Exception {
        CreateShortUrlRequest request = new CreateShortUrlRequest();
        request.setLongUrl("https://www.google.com");
        request.setCustomAlias("mylink");

        mockMvc.perform(post("/api/v1/urls")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.shortCode").value("mylink"));
    }

    @Test
    void createShortUrl_duplicateCustomAlias_returns409() throws Exception {
        // First creation
        CreateShortUrlRequest request = new CreateShortUrlRequest();
        request.setLongUrl("https://www.google.com");
        request.setCustomAlias("taken");

        mockMvc.perform(post("/api/v1/urls")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isCreated());

        // Second creation with same alias
        mockMvc.perform(post("/api/v1/urls")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.message").value(containsString("taken")));
    }

    @Test
    void createShortUrl_missingLongUrl_returns400() throws Exception {
        mockMvc.perform(post("/api/v1/urls")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").exists());
    }

    @Test
    void createShortUrl_invalidUrl_returns400() throws Exception {
        CreateShortUrlRequest request = new CreateShortUrlRequest();
        request.setLongUrl("not-a-url");

        mockMvc.perform(post("/api/v1/urls")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isBadRequest());
    }

    @Test
    void createShortUrl_invalidAliasFormat_returns400() throws Exception {
        CreateShortUrlRequest request = new CreateShortUrlRequest();
        request.setLongUrl("https://google.com");
        request.setCustomAlias("no spaces allowed");

        mockMvc.perform(post("/api/v1/urls")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isBadRequest());
    }

    // ── DELETE /api/v1/urls/{shortCode} ─────────────────────────────────────────

    @Test
    void deleteShortUrl_existing_returns204() throws Exception {
        ShortUrl shortUrl = new ShortUrl("todel1", "https://google.com", false, null);
        shortUrlRepository.save(shortUrl);

        mockMvc.perform(delete("/api/v1/urls/todel1"))
                .andExpect(status().isNoContent());

        assertThat(shortUrlRepository.findByShortCode("todel1").get().isActive()).isFalse();
    }

    @Test
    void deleteShortUrl_unknown_returns404() throws Exception {
        mockMvc.perform(delete("/api/v1/urls/notexist"))
                .andExpect(status().isNotFound());
    }

    // ── GET /api/v1/urls/{shortCode}/info ───────────────────────────────────────

    @Test
    void getInfo_existing_returns200() throws Exception {
        ShortUrl shortUrl = new ShortUrl("info01", "https://google.com", false, null);
        shortUrlRepository.save(shortUrl);

        mockMvc.perform(get("/api/v1/urls/info01/info"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.shortCode").value("info01"))
                .andExpect(jsonPath("$.longUrl").value("https://google.com"))
                .andExpect(jsonPath("$.active").value(true));
    }

    @Test
    void getInfo_unknown_returns404() throws Exception {
        mockMvc.perform(get("/api/v1/urls/notexist/info"))
                .andExpect(status().isNotFound());
    }

    // ── GET /api/v1/urls/{shortCode}/analytics ──────────────────────────────────

    @Test
    void getAnalytics_existing_returns200WithClickCount() throws Exception {
        ShortUrl shortUrl = new ShortUrl("analy1", "https://google.com", false, null);
        shortUrlRepository.save(shortUrl);

        mockMvc.perform(get("/api/v1/urls/analy1/analytics"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.shortCode").value("analy1"))
                .andExpect(jsonPath("$.totalClicks").value(0))
                .andExpect(jsonPath("$.recentClicks").isArray());
    }

    @Test
    void getAnalytics_unknown_returns404() throws Exception {
        mockMvc.perform(get("/api/v1/urls/notexist/analytics"))
                .andExpect(status().isNotFound());
    }
}
