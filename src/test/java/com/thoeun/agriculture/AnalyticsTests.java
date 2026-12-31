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

/** Analytics figures, rule-based insights, and the AI summary being off without a key. */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class AnalyticsTests {

    private static final String API = "/api/v1";
    private final LocalDate today = LocalDate.now();

    @Autowired
    private MockMvc mvc;

    @Autowired
    private ObjectMapper objectMapper;

    private String token;

    @BeforeEach
    void setUp() throws Exception {
        String username = "x" + UUID.randomUUID().toString().substring(0, 8);
        token = data(mvc.perform(json(post(API + "/auth/register"), Map.of("username", username, "email", username + "@example.com",
                "password", "Password123")))).get("accessToken").asText();
    }

    @Test
    void anEmptyOrganizationIsAllGood() throws Exception {
        JsonNode overview = data(mvc.perform(auth(get(API + "/analytics"))).andExpect(status().isOk()));
        assertThat(overview.get("insights").get(0).get("code").asText()).isEqualTo("ALL_GOOD");
        assertThat(overview.at("/figures/farms").asLong()).isZero();
        JsonNode ai = data(mvc.perform(auth(get(API + "/analytics/ai-summary"))).andExpect(status().isOk()));
        assertThat(ai.get("configured").asBoolean()).isFalse();
    }

    @Test
    void problemsBecomeInsightsMostSevereFirst() throws Exception {
        long farmId = data(mvc.perform(json(auth(post(API + "/farms")), Map.of("name", "Insight farm", "location", "Kep")))).get("farmId").asLong();
        mvc.perform(json(auth(post(API + "/inventories")), Map.of("farmId", farmId, "productName", "Urea", "quantity", 0,
                "availableFrom", today.toString(), "pricePerUnit", 1, "reorderLevel", 10))).andExpect(status().isCreated());
        mvc.perform(json(auth(post(API + "/workAssignments")), Map.of("farmId", farmId, "title", "Fix the pump",
                "dueDate", today.minusDays(3).toString()))).andExpect(status().isCreated());
        mvc.perform(json(auth(post(API + "/expenses")), Map.of("farmId", farmId, "expenseType", "Fuel", "amount", 50,
                "expenseDate", today.toString()))).andExpect(status().isCreated());

        JsonNode insights = data(mvc.perform(auth(get(API + "/analytics")))).get("insights");
        List<String> codes = new ArrayList<>();
        insights.forEach(i -> codes.add(i.get("code").asText()));
        assertThat(codes).containsSubsequence("LOW_STOCK", "OVERDUE_TASKS").contains("LOSS_YTD").doesNotContain("ALL_GOOD");
        assertThat(insights.get(0).get("severity").asText()).isEqualTo("CRITICAL"); // stock at zero
        assertThat(insights.get(0).at("/params/items").asText()).isEqualTo("Urea");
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
