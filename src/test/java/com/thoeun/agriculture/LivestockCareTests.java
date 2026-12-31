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

/** Vaccinations, breeding, feed and production, including their effect on stock. */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class LivestockCareTests {

    private static final String API = "/api/v1";
    private final LocalDate today = LocalDate.now();

    @Autowired
    private MockMvc mvc;

    @Autowired
    private ObjectMapper objectMapper;

    private String token;
    private long farmId;
    private long cow;

    @BeforeEach
    void setUp() throws Exception {
        String username = "l" + UUID.randomUUID().toString().substring(0, 8);
        token = data(mvc.perform(json(post(API + "/auth/register"), Map.of("username", username, "email", username + "@example.com",
                "password", "Password123")))).get("accessToken").asText();
        farmId = data(mvc.perform(json(auth(post(API + "/farms")), Map.of("name", "Dairy", "location", "Kampong Cham")))).get("farmId").asLong();
        cow = animal("Cow", "Holstein");
    }

    @Test
    void vaccinationsKeepTheLastVaccinationDate() throws Exception {
        long first = vaccinate(today.minusDays(200));
        vaccinate(today.minusDays(20));
        assertThat(data(mvc.perform(auth(get(API + "/livestock/" + cow)))).get("vaccinationDate").asText()).isEqualTo(today.minusDays(20).toString());
        mvc.perform(json(auth(put(API + "/vaccinations/" + first)), Map.of("livestockId", cow, "vaccine", "FMD",
                "vaccinationDate", today.minusDays(5).toString()))).andExpect(status().isOk());
        assertThat(data(mvc.perform(auth(get(API + "/livestock/" + cow)))).get("vaccinationDate").asText()).isEqualTo(today.minusDays(5).toString());
    }

    @Test
    void breedingWorksOutTheDueDate() throws Exception {
        long bull = animal("Cow", "Brahman bull");
        JsonNode record = data(mvc.perform(json(auth(post(API + "/breedingRecords")), Map.of("livestockId", cow, "sireId", bull,
                "breedingDate", today.minusDays(10).toString()))).andExpect(status().isCreated()));
        assertThat(record.get("expectedDueDate").asText()).isEqualTo(today.minusDays(10).plusDays(283).toString());
        assertThat(record.get("status").asText()).isEqualTo("BRED");
        assertThat(record.get("sireId").asLong()).isEqualTo(bull);
        mvc.perform(json(auth(post(API + "/breedingRecords")), Map.of("livestockId", cow, "sireId", cow,
                "breedingDate", today.toString()))).andExpect(status().isBadRequest());
        mvc.perform(json(auth(put(API + "/breedingRecords/" + record.get("breedingRecordId").asLong())), Map.of("livestockId", cow,
                "breedingDate", today.minusDays(10).toString(), "status", "BIRTHED", "birthDate", today.minusDays(20).toString())))
                .andExpect(status().isBadRequest());
    }

    @Test
    void feedFromStockIsDeductedAndProduceIsAdded() throws Exception {
        long feed = item("Dairy pellets", 200, 0.5);
        long milk = item("Fresh milk", 0, 0.8);
        JsonNode fed = data(mvc.perform(json(auth(post(API + "/feedRecords")), Map.of("farmId", farmId, "feedDate", today.toString(),
                "feedType", "Pellets", "quantity", 30, "livestockId", cow, "inventoryId", feed))).andExpect(status().isCreated()));
        assertThat(fed.get("cost").asDouble()).isEqualTo(15);
        assertThat(fed.get("unit").asText()).isEqualTo("kg");
        assertThat(quantity(feed)).isEqualTo(170);
        mvc.perform(json(auth(post(API + "/feedRecords")), Map.of("farmId", farmId, "feedDate", today.toString(),
                "feedType", "Pellets", "quantity", 999, "inventoryId", feed))).andExpect(status().isBadRequest());

        long produced = data(mvc.perform(json(auth(post(API + "/productionRecords")), Map.of("farmId", farmId, "recordDate", today.toString(),
                "productType", "MILK", "quantity", 18, "livestockId", cow, "inventoryId", milk))).andExpect(status().isCreated()))
                .get("productionRecordId").asLong();
        assertThat(quantity(milk)).isEqualTo(18);
        mvc.perform(auth(delete(API + "/productionRecords/" + produced))).andExpect(status().isOk());
        assertThat(quantity(milk)).isZero();
        mvc.perform(auth(delete(API + "/feedRecords/" + fed.get("feedRecordId").asLong()))).andExpect(status().isOk());
        assertThat(quantity(feed)).isEqualTo(200);
    }

    @Test
    void recordsStayOnTheirFarm() throws Exception {
        long otherFarm = data(mvc.perform(json(auth(post(API + "/farms")), Map.of("name", "Other", "location", "Kep")))).get("farmId").asLong();
        mvc.perform(json(auth(post(API + "/feedRecords")), Map.of("farmId", otherFarm, "feedDate", today.toString(),
                "feedType", "Hay", "quantity", 5, "livestockId", cow))).andExpect(status().isBadRequest());
    }

    @Test
    void deletingAFarmOrAnimalCleansUp() throws Exception {
        long feed = item("Hay", 100, 0.1);
        vaccinate(today);
        mvc.perform(json(auth(post(API + "/breedingRecords")), Map.of("livestockId", cow, "breedingDate", today.toString())))
                .andExpect(status().isCreated());
        long fed = data(mvc.perform(json(auth(post(API + "/feedRecords")), Map.of("farmId", farmId, "feedDate", today.toString(),
                "feedType", "Hay", "quantity", 5, "livestockId", cow, "inventoryId", feed)))).get("feedRecordId").asLong();
        mvc.perform(auth(delete(API + "/livestock/" + cow))).andExpect(status().isOk());
        // The feed record stays, without its animal
        assertThat(data(mvc.perform(auth(get(API + "/feedRecords/" + fed)))).get("livestockId").isNull()).isTrue();
        mvc.perform(auth(delete(API + "/farms/" + farmId))).andExpect(status().isOk());
        mvc.perform(auth(get(API + "/feedRecords/" + fed))).andExpect(status().isNotFound());
    }

    // ---------- helpers ----------

    private long animal(String type, String breed) throws Exception {
        return data(mvc.perform(json(auth(post(API + "/livestock")), Map.of("farmId", farmId, "animalType", type, "breed", breed,
                "dateOfBirth", today.minusYears(3).toString(), "healthStatus", "Healthy")))).get("livestockId").asLong();
    }

    private long vaccinate(LocalDate date) throws Exception {
        return data(mvc.perform(json(auth(post(API + "/vaccinations")), Map.of("livestockId", cow, "vaccine", "FMD",
                "vaccinationDate", date.toString()))).andExpect(status().isCreated())).get("vaccinationId").asLong();
    }

    private long item(String name, double quantity, double price) throws Exception {
        return data(mvc.perform(json(auth(post(API + "/inventories")), Map.of("farmId", farmId, "productName", name, "quantity", quantity,
                "availableFrom", today.toString(), "pricePerUnit", price, "unit", "kg"))).andExpect(status().isCreated())).get("inventoryId").asLong();
    }

    private double quantity(long itemId) throws Exception {
        return data(mvc.perform(auth(get(API + "/inventories/" + itemId)))).get("quantity").asDouble();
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
