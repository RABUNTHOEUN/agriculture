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

/** Inventory as a stock ledger: opening stock, purchases, sales and manual movements. */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class StockTests {

    private static final String API = "/api/v1";
    private final String today = LocalDate.now().toString();

    @Autowired
    private MockMvc mvc;

    @Autowired
    private ObjectMapper objectMapper;

    private String token;
    private long farmId;
    private long supplierId;

    @BeforeEach
    void setUp() throws Exception {
        String username = "s" + UUID.randomUUID().toString().substring(0, 8);
        token = data(mvc.perform(json(post(API + "/auth/register"), Map.of("username", username, "email", username + "@example.com",
                "password", "Password123")))).get("accessToken").asText();
        farmId = data(mvc.perform(json(auth(post(API + "/farms")), Map.of("name", "Stock farm", "location", "Kampot")))).get("farmId").asLong();
        supplierId = data(mvc.perform(json(auth(post(API + "/suppliers")), Map.of("name", "Agro Supply", "category", "FERTILIZER")))
                .andExpect(status().isCreated())).get("supplierId").asLong();
    }

    @Test
    void openingStockIsRecordedAndQuantityOnlyChangesThroughMovements() throws Exception {
        long warehouseId = data(mvc.perform(json(auth(post(API + "/warehouses")), Map.of("farmId", farmId, "name", "Main store")))
                .andExpect(status().isCreated())).get("warehouseId").asLong();
        long itemId = item("Urea", 100, warehouseId);
        assertThat(movements(itemId)).extracting(m -> m.get("source").asText()).containsExactly("OPENING");

        // Editing the item doesn't touch the stock
        mvc.perform(json(auth(put(API + "/inventories/" + itemId)), itemBody("Urea 46%", 999, warehouseId))).andExpect(status().isOk());
        JsonNode item = data(mvc.perform(auth(get(API + "/inventories/" + itemId))));
        assertThat(item.get("productName").asText()).isEqualTo("Urea 46%");
        assertThat(item.get("quantity").asDouble()).isEqualTo(100);
        assertThat(item.get("warehouseId").asLong()).isEqualTo(warehouseId);

        // Manual movements change it, and can't overdraw
        long used = data(mvc.perform(json(auth(post(API + "/stockMovements")), Map.of("inventoryId", itemId, "movementType", "OUT",
                "quantity", 30, "movementDate", today, "reason", "Applied to Paddy 1"))).andExpect(status().isCreated()))
                .get("stockMovementId").asLong();
        assertThat(quantity(itemId)).isEqualTo(70);
        mvc.perform(json(auth(post(API + "/stockMovements")), Map.of("inventoryId", itemId, "movementType", "OUT",
                "quantity", 500, "movementDate", today))).andExpect(status().isBadRequest());
        assertThat(quantity(itemId)).isEqualTo(70);

        mvc.perform(json(auth(put(API + "/stockMovements/" + used)), Map.of("inventoryId", itemId, "movementType", "OUT",
                "quantity", 10, "movementDate", today))).andExpect(status().isOk());
        assertThat(quantity(itemId)).isEqualTo(90);
        mvc.perform(auth(delete(API + "/stockMovements/" + used))).andExpect(status().isOk());
        assertThat(quantity(itemId)).isEqualTo(100);

        // The opening movement is fixed; the warehouse can't go while it holds items
        long opening = movements(itemId).get(0).get("stockMovementId").asLong();
        mvc.perform(auth(delete(API + "/stockMovements/" + opening))).andExpect(status().isBadRequest());
        mvc.perform(auth(delete(API + "/warehouses/" + warehouseId))).andExpect(status().isBadRequest());
    }

    @Test
    void receivingAPurchaseAddsStockAndUnreceivingRemovesIt() throws Exception {
        long itemId = item("NPK 15-15-15", 0, null);
        long purchaseId = data(mvc.perform(json(auth(post(API + "/purchases")), Map.of("farmId", farmId, "supplierId", supplierId,
                "purchaseDate", today))).andExpect(status().isCreated())).get("purchaseId").asLong();
        long line = data(mvc.perform(json(auth(post(API + "/purchaseItems")), Map.of("purchaseId", purchaseId, "inventoryId", itemId,
                "quantity", 40, "unitPrice", 1.25))).andExpect(status().isCreated())).get("purchaseItemId").asLong();
        JsonNode purchase = data(mvc.perform(auth(get(API + "/purchases/" + purchaseId))));
        assertThat(purchase.get("status").asText()).isEqualTo("ORDERED");
        assertThat(purchase.get("totalAmount").asDouble()).isEqualTo(50);
        assertThat(quantity(itemId)).isZero();

        // Received: stock in
        mvc.perform(json(auth(put(API + "/purchases/" + purchaseId)), purchaseBody("RECEIVED"))).andExpect(status().isOk());
        assertThat(quantity(itemId)).isEqualTo(40);
        // A line added or changed on a received purchase moves stock right away
        mvc.perform(json(auth(put(API + "/purchaseItems/" + line)), Map.of("purchaseId", purchaseId, "inventoryId", itemId,
                "quantity", 60, "unitPrice", 1.25))).andExpect(status().isOk());
        assertThat(quantity(itemId)).isEqualTo(60);
        assertThat(data(mvc.perform(auth(get(API + "/purchases/" + purchaseId)))).get("totalAmount").asDouble()).isEqualTo(75);
        // The total can't be set by the client
        mvc.perform(json(auth(put(API + "/purchases/" + purchaseId)), withTotal(purchaseBody("RECEIVED")))).andExpect(status().isOk());
        assertThat(data(mvc.perform(auth(get(API + "/purchases/" + purchaseId)))).get("totalAmount").asDouble()).isEqualTo(75);

        // Purchase movements can only be changed through the purchase
        JsonNode purchaseMovement = movements(itemId).stream().filter(m -> m.get("source").asText().equals("PURCHASE")).findFirst().orElseThrow();
        mvc.perform(auth(delete(API + "/stockMovements/" + purchaseMovement.get("stockMovementId").asLong()))).andExpect(status().isBadRequest());

        // Back to ordered: stock out again; deleting a received purchase also reverses
        mvc.perform(json(auth(put(API + "/purchases/" + purchaseId)), purchaseBody("ORDERED"))).andExpect(status().isOk());
        assertThat(quantity(itemId)).isZero();
        mvc.perform(json(auth(put(API + "/purchases/" + purchaseId)), purchaseBody("RECEIVED"))).andExpect(status().isOk());
        assertThat(quantity(itemId)).isEqualTo(60);
        mvc.perform(auth(delete(API + "/purchases/" + purchaseId))).andExpect(status().isOk());
        assertThat(quantity(itemId)).isZero();
        mvc.perform(auth(get(API + "/purchaseItems/" + line))).andExpect(status().isNotFound());
    }

    @Test
    void salesTakeFromStock() throws Exception {
        long itemId = item("Paddy rice", 1000, null);
        Map<String, Object> sale = new HashMap<>(Map.of("farmId", farmId, "productName", "Paddy rice", "quantitySold", 300,
                "saleDate", today, "revenue", 150, "buyerName", "Mill Co", "inventoryId", itemId));
        long saleId = data(mvc.perform(json(auth(post(API + "/sales")), sale)).andExpect(status().isCreated())).get("saleId").asLong();
        assertThat(quantity(itemId)).isEqualTo(700);

        sale.put("quantitySold", 400);
        mvc.perform(json(auth(put(API + "/sales/" + saleId)), sale)).andExpect(status().isOk());
        assertThat(quantity(itemId)).isEqualTo(600);

        // Can't sell more than there is; nothing changes
        sale.put("quantitySold", 5000);
        mvc.perform(json(auth(put(API + "/sales/" + saleId)), sale)).andExpect(status().isBadRequest());
        assertThat(quantity(itemId)).isEqualTo(600);

        // The item can't be deleted while a sale uses it
        mvc.perform(auth(delete(API + "/inventories/" + itemId))).andExpect(status().isBadRequest());
        mvc.perform(auth(delete(API + "/sales/" + saleId))).andExpect(status().isOk());
        assertThat(quantity(itemId)).isEqualTo(1000);
        mvc.perform(auth(delete(API + "/inventories/" + itemId))).andExpect(status().isOk());
    }

    @Test
    void deletingAFarmRemovesItsWholeStockChain() throws Exception {
        long warehouseId = data(mvc.perform(json(auth(post(API + "/warehouses")), Map.of("farmId", farmId, "name", "Shed")))).get("warehouseId").asLong();
        long itemId = item("Seed", 50, warehouseId);
        long purchaseId = data(mvc.perform(json(auth(post(API + "/purchases")), Map.of("farmId", farmId, "supplierId", supplierId,
                "purchaseDate", today, "status", "RECEIVED")))).get("purchaseId").asLong();
        mvc.perform(json(auth(post(API + "/purchaseItems")), Map.of("purchaseId", purchaseId, "inventoryId", itemId, "quantity", 5, "unitPrice", 2)))
                .andExpect(status().isCreated());
        mvc.perform(json(auth(post(API + "/sales")), Map.of("farmId", farmId, "productName", "Seed", "quantitySold", 10,
                "saleDate", today, "revenue", 20, "buyerName", "Neighbour", "inventoryId", itemId))).andExpect(status().isCreated());

        mvc.perform(auth(delete(API + "/farms/" + farmId))).andExpect(status().isOk());
        mvc.perform(auth(get(API + "/inventories/" + itemId))).andExpect(status().isNotFound());
        mvc.perform(auth(get(API + "/warehouses/" + warehouseId))).andExpect(status().isNotFound());
        mvc.perform(auth(get(API + "/purchases/" + purchaseId))).andExpect(status().isNotFound());
        // Suppliers belong to the organization, not the farm
        mvc.perform(auth(get(API + "/suppliers/" + supplierId))).andExpect(status().isOk());
        mvc.perform(auth(delete(API + "/suppliers/" + supplierId))).andExpect(status().isOk());
    }

    // ---------- helpers ----------

    private long item(String name, double quantity, Long warehouseId) throws Exception {
        return data(mvc.perform(json(auth(post(API + "/inventories")), itemBody(name, quantity, warehouseId))).andExpect(status().isCreated()))
                .get("inventoryId").asLong();
    }

    private Map<String, Object> itemBody(String name, double quantity, Long warehouseId) {
        Map<String, Object> body = new HashMap<>(Map.of("farmId", farmId, "productName", name, "quantity", quantity,
                "availableFrom", today, "pricePerUnit", 1, "unit", "kg", "category", "FERTILIZER", "reorderLevel", 20));
        if (warehouseId != null) body.put("warehouseId", warehouseId);
        return body;
    }

    private Map<String, Object> purchaseBody(String status) {
        return new HashMap<>(Map.of("farmId", farmId, "supplierId", supplierId, "purchaseDate", today, "status", status));
    }

    private static Map<String, Object> withTotal(Map<String, Object> body) {
        body.put("totalAmount", 1);
        return body;
    }

    private double quantity(long itemId) throws Exception {
        return data(mvc.perform(auth(get(API + "/inventories/" + itemId)))).get("quantity").asDouble();
    }

    private List<JsonNode> movements(long itemId) throws Exception {
        List<JsonNode> mine = new ArrayList<>();
        data(mvc.perform(auth(get(API + "/stockMovements")))).forEach(m -> {
            if (m.get("inventoryId").asLong() == itemId) mine.add(m);
        });
        return mine;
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
