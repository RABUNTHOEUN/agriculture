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
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import java.time.LocalDate;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Create / list / update / delete for every resource, the way the dashboard calls them:
 * parents are sent and returned as plain IDs (farmId, fieldId, livestockId).
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class ResourceCrudTests {

    private static final String API = "/api/v1";
    private static final String PAST = LocalDate.now().minusDays(10).toString();
    private static final String FUTURE = LocalDate.now().plusDays(30).toString();

    @Autowired
    private MockMvc mvc;

    @Autowired
    private ObjectMapper objectMapper;

    private String token;

    @BeforeEach
    void login() throws Exception {
        String body = mvc.perform(json(post(API + "/auth/login"), Map.of("username", "admin", "password", "AdminPass123")))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        token = objectMapper.readTree(body).get("data").get("accessToken").asText();
    }

    @Test
    void everyResourceSupportsFullCrudWithParentIds() throws Exception {
        String s = suffix();
        long farmId = crud("farms", "farmId",
                map("name", "Farm " + s, "location", "Battambang", "ownerName", "Dara"),
                "location", "Kampot", false);

        long fieldId = crud("fields", "fieldId",
                map("farmId", farmId, "fieldName", "North " + s, "size", 12.5, "cropType", "Rice"),
                "cropType", "Corn", false);
        crud("crops", "cropId",
                map("fieldId", fieldId, "cropName", "Rice " + s, "plantingDate", PAST, "expectedYield", 3.2),
                "expectedYield", 4.1, true);
        crud("soils", "soilId",
                map("fieldId", fieldId, "ph", 6.5, "nitrogenLevel", 20, "phosphorusLevel", 15,
                        "potassiumLevel", 10, "moistureLevel", 30, "testDate", PAST),
                "moistureLevel", 35, true);
        crud("irrigation", "irrigationId",
                map("fieldId", fieldId, "irrigationDate", PAST, "waterUsed", 500,
                        "moistureLevelBefore", 20, "moistureLevelAfter", 45),
                "waterUsed", 600, true);

        long livestockId = crud("livestock", "livestockId",
                map("farmId", farmId, "animalType", "Cow", "breed", "Angus", "dateOfBirth", "2022-01-01",
                        "healthStatus", "Healthy", "vaccinationDate", PAST),
                "healthStatus", "Sick", false);
        // A second animal of the same type must be allowed
        crud("livestock", "livestockId",
                map("farmId", farmId, "animalType", "Cow", "breed", "Brahman", "dateOfBirth", "2023-01-01",
                        "healthStatus", "Healthy", "vaccinationDate", PAST),
                "breed", "Wagyu", true);
        crud("healthRecords", "healthRecordId",
                map("livestockId", livestockId, "checkupDate", PAST, "diagnosis", "Fever",
                        "treatment", "Antibiotics", "nextCheckupDate", FUTURE),
                "treatment", "Rest and fluids", true);

        crud("inventories", "inventoryId",
                map("farmId", farmId, "productName", "Fertilizer " + s, "quantity", 100,
                        "availableFrom", PAST, "pricePerUnit", 2.5),
                "pricePerUnit", 3, true); // quantity is stock, changed only by movements
        crud("sales", "saleId",
                map("farmId", farmId, "productName", "Rice", "quantitySold", 10, "saleDate", PAST,
                        "revenue", 250, "buyerName", "Market Co"),
                "revenue", 300, true);
        crud("expenses", "expenseId",
                map("farmId", farmId, "expenseType", "Fuel", "amount", 40, "expenseDate", PAST, "description", "Tractor"),
                "amount", 45, true);
        crud("revenue", "revenueId",
                map("farmId", farmId, "productName", "Rice", "revenueAmount", 250, "revenueDate", PAST),
                "revenueAmount", 275, true);
        crud("marketPrices", "marketPriceId",
                map("productName", "Rice", "marketLocation", "Phnom Penh", "price", 1.2, "dateRecorded", PAST),
                "price", 1.3, true);
        crud("sustainabilityPractices", "practiceId",
                map("farmId", farmId, "practiceName", "Crop rotation " + s, "implementationDate", PAST,
                        "certificationReceived", false),
                "certificationReceived", true, true);
        crud("certifications", "certificationId",
                map("farmId", farmId, "certificationName", "Organic " + s, "issueDate", PAST, "validUntil", FUTURE),
                "validUntil", LocalDate.now().plusDays(60).toString(), true);
        crud("weatherData", "weatherId",
                map("farmId", farmId, "temperature", 31.5, "humidity", 70, "rainfall", 12,
                        "windSpeed", 5, "weatherDate", PAST),
                "rainfall", 15, true);
    }

    @Test
    void childRecordsCanMoveToAnotherParent() throws Exception {
        String s = suffix();
        long farmA = create("farms", "farmId", map("name", "Move A " + s, "location", "Pursat"));
        long farmB = create("farms", "farmId", map("name", "Move B " + s, "location", "Kep"));
        long fieldId = create("fields", "fieldId", map("farmId", farmA, "fieldName", "Mover " + s));

        String moved = mvc.perform(json(auth(put(API + "/fields/" + fieldId)), map("farmId", farmB, "fieldName", "Mover " + s)))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        assertThat(data(moved).get("farmId").asLong()).isEqualTo(farmB);
        String fetched = mvc.perform(auth(get(API + "/fields/" + fieldId))).andReturn().getResponse().getContentAsString();
        assertThat(data(fetched).get("farmId").asLong()).isEqualTo(farmB);

        // Same for a grandchild: a crop moving between fields
        long fieldB = create("fields", "fieldId", map("farmId", farmB, "fieldName", "Target " + s));
        long cropId = create("crops", "cropId", map("fieldId", fieldId, "cropName", "Mover crop " + s, "plantingDate", PAST));
        String crop = mvc.perform(json(auth(put(API + "/crops/" + cropId)),
                        map("fieldId", fieldB, "cropName", "Mover crop " + s, "plantingDate", PAST)))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        assertThat(data(crop).get("fieldId").asLong()).isEqualTo(fieldB);

        // Unknown parent: 404, and nothing changes
        mvc.perform(json(auth(put(API + "/fields/" + fieldId)), map("farmId", 999_999, "fieldName", "Mover " + s)))
                .andExpect(status().isNotFound());
        String after = mvc.perform(auth(get(API + "/fields/" + fieldId))).andReturn().getResponse().getContentAsString();
        assertThat(data(after).get("farmId").asLong()).isEqualTo(farmB);
    }

    @Test
    void missingParentIdIsAValidationErrorNotA500() throws Exception {
        mvc.perform(json(auth(post(API + "/fields")), map("fieldName", "Orphan", "size", 1)))
                .andExpect(status().isBadRequest());
    }

    @Test
    void parentJsonDoesNotEmbedChildren() throws Exception {
        long farmId = create("farms", "farmId", map("name", "Solo " + suffix(), "location", "Takeo"));
        JsonNode farm = data(mvc.perform(auth(get(API + "/farms/" + farmId))).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString());
        assertThat(farm.has("fields")).isFalse();
        assertThat(farm.has("salesList")).isFalse();
    }

    /** Creates, lists, updates one field, optionally deletes; returns the new ID. */
    private long crud(String path, String idField, Map<String, Object> body,
                      String updateKey, Object updateValue, boolean delete) throws Exception {
        long id = create(path, idField, body);

        String list = mvc.perform(auth(get(API + "/" + path))).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        assertThat(data(list).findValues(idField).stream().map(JsonNode::asLong)).as(path).contains(id);

        Map<String, Object> update = new HashMap<>(body);
        update.put(updateKey, updateValue);
        String updated = mvc.perform(json(auth(put(API + "/" + path + "/" + id)), update))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        assertThat(data(updated).get(updateKey).asText()).as(path + " update").isEqualTo(String.valueOf(updateValue));

        if (delete) {
            mvc.perform(auth(delete(API + "/" + path + "/" + id))).andExpect(status().isOk());
            mvc.perform(auth(get(API + "/" + path + "/" + id))).andExpect(status().isNotFound());
        }
        return id;
    }

    private long create(String path, String idField, Map<String, Object> body) throws Exception {
        var result = mvc.perform(json(auth(post(API + "/" + path)), body)).andReturn().getResponse();
        assertThat(result.getStatus()).as(path + " create: " + result.getContentAsString()).isIn(200, 201);
        JsonNode created = data(result.getContentAsString());
        for (String key : body.keySet()) {
            if (key.endsWith("Id")) {
                assertThat(created.get(key).asLong()).as(path + "." + key).isEqualTo(((Number) body.get(key)).longValue());
            }
        }
        return created.get(idField).asLong();
    }

    private JsonNode data(String body) throws Exception {
        return objectMapper.readTree(body).get("data");
    }

    private static Map<String, Object> map(Object... kv) {
        Map<String, Object> m = new HashMap<>();
        for (int i = 0; i < kv.length; i += 2) {
            m.put((String) kv[i], kv[i + 1]);
        }
        return m;
    }

    private static String suffix() {
        return UUID.randomUUID().toString().substring(0, 8);
    }

    private MockHttpServletRequestBuilder auth(MockHttpServletRequestBuilder request) {
        return request.header(HttpHeaders.AUTHORIZATION, "Bearer " + token);
    }

    private MockHttpServletRequestBuilder json(MockHttpServletRequestBuilder request, Object body) throws Exception {
        return request.contentType(MediaType.APPLICATION_JSON).content(objectMapper.writeValueAsString(body));
    }
}
