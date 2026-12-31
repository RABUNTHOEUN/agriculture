package com.thoeun.agriculture;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Documents (upload, list per record, download, isolation) and organization settings. */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class DocumentSettingsTests {

    private static final String API = "/api/v1";

    @Autowired
    private MockMvc mvc;

    @Autowired
    private ObjectMapper objectMapper;

    private String token;

    @BeforeEach
    void setUp() throws Exception {
        token = signUp();
    }

    private String signUp() throws Exception {
        String username = "d" + UUID.randomUUID().toString().substring(0, 8);
        return data(mvc.perform(json(post(API + "/auth/register"), Map.of("username", username, "email", username + "@example.com",
                "password", "Password123")))).get("accessToken").asText();
    }

    @Test
    void documentsAreUploadedAttachedDownloadedAndIsolated() throws Exception {
        var file = new org.springframework.mock.web.MockMultipartFile("file", "organic-cert.pdf", "application/pdf", "%PDF-1.4 test".getBytes());
        JsonNode doc = data(mvc.perform(multipart(API + "/documents").file(file).param("title", "Organic certificate")
                .param("resource", "certifications").param("entityId", "7")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)).andExpect(status().isCreated()));
        long id = doc.get("documentId").asLong();
        assertThat(doc.has("data")).isFalse();
        assertThat(doc.get("sizeBytes").asLong()).isEqualTo(13);

        assertThat(data(mvc.perform(auth(get(API + "/documents?resource=certifications&entityId=7")))).size()).isEqualTo(1);
        assertThat(data(mvc.perform(auth(get(API + "/documents?resource=certifications&entityId=8")))).size()).isZero();
        var download = mvc.perform(auth(get(API + "/documents/" + id + "/download"))).andExpect(status().isOk()).andReturn().getResponse();
        assertThat(download.getContentAsString()).isEqualTo("%PDF-1.4 test");
        assertThat(download.getHeader(HttpHeaders.CONTENT_DISPOSITION)).startsWith("inline").contains("organic-cert.pdf");

        // Another organization can't see or fetch it; unknown record types are refused
        String other = signUp();
        mvc.perform(get(API + "/documents/" + id + "/download").header(HttpHeaders.AUTHORIZATION, "Bearer " + other)).andExpect(status().isNotFound());
        mvc.perform(multipart(API + "/documents").file(file).param("resource", "nope").header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
                .andExpect(status().isBadRequest());
        mvc.perform(auth(delete(API + "/documents/" + id))).andExpect(status().isOk());
    }

    @Test
    void settingsHaveDefaultsAndAreValidated() throws Exception {
        JsonNode defaults = data(mvc.perform(auth(get(API + "/settings"))).andExpect(status().isOk()));
        assertThat(defaults.get("currency").asText()).isEqualTo("USD");
        assertThat(defaults.get("defaultLanguage").asText()).isEqualTo("km");
        mvc.perform(json(auth(put(API + "/settings")), Map.of("currency", "KHR", "defaultLanguage", "en", "taxId", "K001-123")))
                .andExpect(status().isOk());
        assertThat(data(mvc.perform(auth(get(API + "/settings")))).get("currency").asText()).isEqualTo("KHR");
        mvc.perform(json(auth(put(API + "/settings")), Map.of("currency", "dollars", "defaultLanguage", "en"))).andExpect(status().isBadRequest());
        // Each organization has its own
        assertThat(data(mvc.perform(get(API + "/settings").header(HttpHeaders.AUTHORIZATION, "Bearer " + signUp()))).get("currency").asText()).isEqualTo("USD");
    }

    private JsonNode data(ResultActions result) throws Exception {
        return objectMapper.readTree(result.andReturn().getResponse().getContentAsString()).get("data");
    }

    private MockHttpServletRequestBuilder json(MockHttpServletRequestBuilder request, Object body) throws Exception {
        return request.contentType(MediaType.APPLICATION_JSON).content(objectMapper.writeValueAsString(body));
    }

    private MockHttpServletRequestBuilder auth(MockHttpServletRequestBuilder request) {
        return request.header(HttpHeaders.AUTHORIZATION, "Bearer " + token);
    }
}
