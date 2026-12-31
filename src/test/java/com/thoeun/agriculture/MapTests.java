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
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Map data: farm positions and field boundaries survive ordinary edits. */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class MapTests {

    private static final String API = "/api/v1";

    @Autowired
    private MockMvc mvc;

    @Autowired
    private ObjectMapper objectMapper;

    private String token;

    @BeforeEach
    void setUp() throws Exception {
        String username = "m" + UUID.randomUUID().toString().substring(0, 8);
        token = data(mvc.perform(json(post(API + "/auth/register"), Map.of("username", username, "email", username + "@example.com",
                "password", "Password123")))).get("accessToken").asText();
    }

    @Test
    void positionsAndBoundariesAreKeptByOrdinaryEdits() throws Exception {
        long farmId = data(mvc.perform(json(auth(post(API + "/farms")), Map.of("name", "Mapped", "location", "Takeo")))).get("farmId").asLong();
        mvc.perform(json(auth(put(API + "/farms/" + farmId)), Map.of("name", "Mapped", "location", "Takeo", "latitude", 11.0, "longitude", 104.8)))
                .andExpect(status().isOk());
        mvc.perform(json(auth(put(API + "/farms/" + farmId)), Map.of("name", "Mapped farm", "location", "Takeo"))).andExpect(status().isOk());
        JsonNode farm = data(mvc.perform(auth(get(API + "/farms/" + farmId))));
        assertThat(farm.get("latitude").asDouble()).isEqualTo(11.0);
        assertThat(farm.get("name").asText()).isEqualTo("Mapped farm");
        mvc.perform(json(auth(put(API + "/farms/" + farmId)), Map.of("name", "Mapped", "location", "Takeo", "latitude", 95, "longitude", 0)))
                .andExpect(status().isBadRequest());

        long fieldId = data(mvc.perform(json(auth(post(API + "/fields")), Map.of("farmId", farmId, "fieldName", "Paddy")))).get("fieldId").asLong();
        String boundary = "[[11.0,104.8],[11.001,104.8],[11.001,104.801]]";
        mvc.perform(json(auth(put(API + "/fields/" + fieldId)), Map.of("farmId", farmId, "fieldName", "Paddy", "boundary", boundary,
                "latitude", 11.0006, "longitude", 104.8003, "size", 0.6))).andExpect(status().isOk());
        mvc.perform(json(auth(put(API + "/fields/" + fieldId)), Map.of("farmId", farmId, "fieldName", "Paddy 1", "size", 0.6))).andExpect(status().isOk());
        JsonNode field = data(mvc.perform(auth(get(API + "/fields/" + fieldId))));
        assertThat(field.get("boundary").asText()).isEqualTo(boundary);
        assertThat(field.get("fieldName").asText()).isEqualTo("Paddy 1");

        // Too few points or garbage is refused; an empty boundary clears it
        mvc.perform(json(auth(put(API + "/fields/" + fieldId)), Map.of("farmId", farmId, "fieldName", "Paddy", "boundary", "[[1,2],[3,4]]")))
                .andExpect(status().isBadRequest());
        mvc.perform(json(auth(put(API + "/fields/" + fieldId)), Map.of("farmId", farmId, "fieldName", "Paddy", "boundary", "nope")))
                .andExpect(status().isBadRequest());
        mvc.perform(json(auth(put(API + "/fields/" + fieldId)), Map.of("farmId", farmId, "fieldName", "Paddy", "boundary", ""))).andExpect(status().isOk());
        assertThat(data(mvc.perform(auth(get(API + "/fields/" + fieldId)))).get("boundary").isNull()).isTrue();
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
