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
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Crop cycles: repeatable plantings, activities, and harvests rolling up into the crop. */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class PlantingTests {

    private static final String API = "/api/v1";

    @Autowired
    private MockMvc mvc;

    @Autowired
    private ObjectMapper objectMapper;

    private String token;
    private long fieldId;
    private final LocalDate planted = LocalDate.now().minusDays(90);

    @BeforeEach
    void setUp() throws Exception {
        String username = "p" + UUID.randomUUID().toString().substring(0, 8);
        token = data(mvc.perform(json(post(API + "/auth/register"), Map.of("username", username, "email", username + "@example.com",
                "password", "Password123", "organizationName", "Org " + username)))).get("accessToken").asText();
        long farmId = data(mvc.perform(json(auth(post(API + "/farms")), Map.of("name", "Rice farm", "location", "Takeo")))).get("farmId").asLong();
        fieldId = data(mvc.perform(json(auth(post(API + "/fields")), Map.of("farmId", farmId, "fieldName", "Paddy 1", "size", 2))))
                .get("fieldId").asLong();
    }

    @Test
    void theSameCropCanBePlantedEverySeason() throws Exception {
        long wet = crop("Rice", "Wet season", planted, null);
        long dry = crop("Rice", "Dry season", LocalDate.now().plusDays(30), "PLANNED");
        assertThat(wet).isNotEqualTo(dry);
        JsonNode planned = data(mvc.perform(auth(get(API + "/crops/" + dry))));
        assertThat(planned.get("status").asText()).isEqualTo("PLANNED");
        assertThat(data(mvc.perform(auth(get(API + "/crops/" + wet)))).get("status").asText()).isEqualTo("PLANTED");
    }

    @Test
    void activitiesAreRecordedAgainstTheCycle() throws Exception {
        long cropId = crop("Rice", "Wet season", planted, null);
        JsonNode activity = data(mvc.perform(json(auth(post(API + "/cropActivities")), Map.of("cropId", cropId,
                "activityType", "FERTILIZING", "activityDate", planted.plusDays(20).toString(), "inputUsed", "Urea",
                "quantity", 50, "unit", "kg", "cost", 35.5))).andExpect(status().isCreated()));
        assertThat(activity.get("status").asText()).isEqualTo("DONE");
        assertThat(activity.get("cropId").asLong()).isEqualTo(cropId);

        long id = activity.get("cropActivityId").asLong();
        mvc.perform(json(auth(put(API + "/cropActivities/" + id)), Map.of("cropId", cropId, "activityType", "SPRAYING",
                "activityDate", planted.plusDays(25).toString(), "status", "PLANNED"))).andExpect(status().isOk());
        JsonNode updated = data(mvc.perform(auth(get(API + "/cropActivities/" + id))));
        assertThat(updated.get("activityType").asText()).isEqualTo("SPRAYING");
        assertThat(updated.get("status").asText()).isEqualTo("PLANNED");
        assertThat(updated.get("inputUsed").isNull()).isTrue();

        // Missing parent and unknown enum values are 400s
        mvc.perform(json(auth(post(API + "/cropActivities")), Map.of("activityType", "WEEDING", "activityDate", planted.toString())))
                .andExpect(status().isBadRequest());
        mvc.perform(json(auth(post(API + "/cropActivities")), Map.of("cropId", 999999, "activityType", "WEEDING",
                "activityDate", planted.toString()))).andExpect(status().isNotFound());
    }

    @Test
    void harvestsRollUpIntoTheCrop() throws Exception {
        long cropId = crop("Rice", "Wet season", planted, null);
        long first = harvest(cropId, planted.plusDays(85), 1200, false).get("harvestId").asLong();
        JsonNode crop = data(mvc.perform(auth(get(API + "/crops/" + cropId))));
        assertThat(crop.get("actualYield").asDouble()).isEqualTo(1.2);
        assertThat(crop.get("status").asText()).isEqualTo("GROWING");

        harvest(cropId, planted.plusDays(88), 800, true);
        crop = data(mvc.perform(auth(get(API + "/crops/" + cropId))));
        assertThat(crop.get("actualYield").asDouble()).isEqualTo(2.0);
        assertThat(crop.get("status").asText()).isEqualTo("HARVESTED");
        assertThat(crop.get("harvestDate").asText()).isEqualTo(planted.plusDays(88).toString());

        // Moving a harvest to another cycle recalculates both
        long other = crop("Rice", "Dry season", planted, null);
        mvc.perform(json(auth(put(API + "/harvests/" + first)), Map.of("cropId", other, "harvestDate", planted.plusDays(85).toString(),
                "quantity", 1200))).andExpect(status().isOk());
        assertThat(data(mvc.perform(auth(get(API + "/crops/" + cropId)))).get("actualYield").asDouble()).isEqualTo(0.8);
        assertThat(data(mvc.perform(auth(get(API + "/crops/" + other)))).get("actualYield").asDouble()).isEqualTo(1.2);

        // A harvest can't predate the planting
        mvc.perform(json(auth(post(API + "/harvests")), Map.of("cropId", cropId, "harvestDate", planted.minusDays(1).toString(),
                "quantity", 10))).andExpect(status().isBadRequest());

        // Deleting the moved harvest empties the other cycle again
        mvc.perform(auth(delete(API + "/harvests/" + first))).andExpect(status().isOk());
        assertThat(data(mvc.perform(auth(get(API + "/crops/" + other)))).get("actualYield").isNull()).isTrue();
    }

    @Test
    void deletingACropDeletesItsActivitiesAndHarvests() throws Exception {
        long cropId = crop("Maize", null, planted, null);
        long activity = data(mvc.perform(json(auth(post(API + "/cropActivities")), Map.of("cropId", cropId,
                "activityType", "WEEDING", "activityDate", planted.plusDays(10).toString())))).get("cropActivityId").asLong();
        long harvest = harvest(cropId, planted.plusDays(60), 500, true).get("harvestId").asLong();

        mvc.perform(auth(delete(API + "/crops/" + cropId))).andExpect(status().isOk());
        mvc.perform(auth(get(API + "/cropActivities/" + activity))).andExpect(status().isNotFound());
        mvc.perform(auth(get(API + "/harvests/" + harvest))).andExpect(status().isNotFound());
    }

    @Test
    void anotherOrganizationsCropCantBeReferenced() throws Exception {
        long cropId = crop("Rice", null, planted, null);
        String other = "o" + UUID.randomUUID().toString().substring(0, 8);
        String otherToken = data(mvc.perform(json(post(API + "/auth/register"), Map.of("username", other, "email", other + "@example.com",
                "password", "Password123")))).get("accessToken").asText();
        mvc.perform(json(post(API + "/harvests").header(HttpHeaders.AUTHORIZATION, "Bearer " + otherToken),
                Map.of("cropId", cropId, "harvestDate", LocalDate.now().toString(), "quantity", 5))).andExpect(status().isNotFound());
        mvc.perform(get(API + "/harvests").header(HttpHeaders.AUTHORIZATION, "Bearer " + otherToken)).andExpect(status().isOk());
    }

    // ---------- helpers ----------

    private long crop(String name, String season, LocalDate plantingDate, String status) throws Exception {
        Map<String, Object> body = new HashMap<>(Map.of("fieldId", fieldId, "cropName", name, "plantingDate", plantingDate.toString(),
                "expectedYield", 2.5, "areaPlanted", 2));
        if (season != null) body.put("season", season);
        if (status != null) body.put("status", status);
        return data(mvc.perform(json(auth(post(API + "/crops")), body)).andExpect(status().isCreated())).get("cropId").asLong();
    }

    private JsonNode harvest(long cropId, LocalDate date, double kg, boolean last) throws Exception {
        return data(mvc.perform(json(auth(post(API + "/harvests")), Map.of("cropId", cropId, "harvestDate", date.toString(),
                "quantity", kg, "qualityGrade", "A", "finalHarvest", last))).andExpect(status().isCreated()));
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
