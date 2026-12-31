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

/** Products, customer orders (stock on delivery), turning an order into an invoice, and compliance. */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class MarketTests {

    private static final String API = "/api/v1";
    private final String today = LocalDate.now().toString();

    @Autowired
    private MockMvc mvc;

    @Autowired
    private ObjectMapper objectMapper;

    private String token;
    private long farmId;
    private long customerId;
    private long itemId;
    private long productId;

    @BeforeEach
    void setUp() throws Exception {
        String username = "k" + UUID.randomUUID().toString().substring(0, 8);
        token = data(mvc.perform(json(post(API + "/auth/register"), Map.of("username", username, "email", username + "@example.com",
                "password", "Password123")))).get("accessToken").asText();
        farmId = data(mvc.perform(json(auth(post(API + "/farms")), Map.of("name", "Market farm", "location", "Siem Reap")))).get("farmId").asLong();
        customerId = data(mvc.perform(json(auth(post(API + "/customers")), Map.of("name", "Phsar Leu stall")))).get("customerId").asLong();
        itemId = data(mvc.perform(json(auth(post(API + "/inventories")), Map.of("farmId", farmId, "productName", "Mangoes", "quantity", 100,
                "availableFrom", today, "pricePerUnit", 0.5, "unit", "kg")))).get("inventoryId").asLong();
        JsonNode product = data(mvc.perform(json(auth(post(API + "/products")), Map.of("farmId", farmId, "name", "Keo Romeat mango",
                "category", "FRUIT", "price", 1.2, "inventoryId", itemId))).andExpect(status().isCreated()));
        productId = product.get("productId").asLong();
        assertThat(product.get("unit").asText()).isEqualTo("kg");
    }

    @Test
    void deliveringAnOrderTakesStockAndItCanBeInvoicedOnce() throws Exception {
        JsonNode order = data(mvc.perform(json(auth(post(API + "/salesOrders")), Map.of("farmId", farmId, "customerId", customerId,
                "orderDate", today))).andExpect(status().isCreated()));
        long orderId = order.get("salesOrderId").asLong();
        assertThat(order.get("orderNumber").asText()).isEqualTo("SO-0001");
        long line = data(mvc.perform(json(auth(post(API + "/orderItems")), Map.of("salesOrderId", orderId, "productId", productId, "quantity", 30)))
                .andExpect(status().isCreated())).get("orderItemId").asLong();
        assertThat(data(mvc.perform(auth(get(API + "/salesOrders/" + orderId)))).get("total").asDouble()).isEqualTo(36);
        assertThat(quantity()).isEqualTo(100);

        Map<String, Object> body = new HashMap<>(Map.of("farmId", farmId, "customerId", customerId, "orderDate", today, "status", "DELIVERED"));
        mvc.perform(json(auth(put(API + "/salesOrders/" + orderId)), body)).andExpect(status().isOk());
        assertThat(quantity()).isEqualTo(70);
        // Changing a line on a delivered order adjusts the stock
        mvc.perform(json(auth(put(API + "/orderItems/" + line)), Map.of("salesOrderId", orderId, "productId", productId, "quantity", 40, "unitPrice", 1.2)))
                .andExpect(status().isOk());
        assertThat(quantity()).isEqualTo(60);

        JsonNode invoice = data(mvc.perform(auth(post(API + "/salesOrders/" + orderId + "/invoice"))).andExpect(status().isCreated()));
        assertThat(invoice.get("total").asDouble()).isEqualTo(48);
        assertThat(data(mvc.perform(auth(get(API + "/salesOrders/" + orderId)))).get("invoiceId").asLong()).isEqualTo(invoice.get("invoiceId").asLong());
        mvc.perform(auth(post(API + "/salesOrders/" + orderId + "/invoice"))).andExpect(status().isConflict());

        // Back to confirmed puts the stock back; products and customers on orders stay
        body.put("status", "CONFIRMED");
        mvc.perform(json(auth(put(API + "/salesOrders/" + orderId)), body)).andExpect(status().isOk());
        assertThat(quantity()).isEqualTo(100);
        mvc.perform(auth(delete(API + "/products/" + productId))).andExpect(status().isBadRequest());
        mvc.perform(auth(delete(API + "/customers/" + customerId))).andExpect(status().isBadRequest());
    }

    @Test
    void complianceItemsAndFarmDeletion() throws Exception {
        mvc.perform(json(auth(post(API + "/complianceItems")), Map.of("farmId", farmId, "requirement", "Pesticide application records",
                "category", "PESTICIDE_USE", "status", "COMPLIANT"))).andExpect(status().isCreated());
        long orderId = data(mvc.perform(json(auth(post(API + "/salesOrders")), Map.of("farmId", farmId, "customerId", customerId,
                "orderDate", today)))).get("salesOrderId").asLong();
        mvc.perform(json(auth(post(API + "/orderItems")), Map.of("salesOrderId", orderId, "productId", productId, "quantity", 2)))
                .andExpect(status().isCreated());
        mvc.perform(auth(delete(API + "/farms/" + farmId))).andExpect(status().isOk());
        mvc.perform(auth(get(API + "/salesOrders/" + orderId))).andExpect(status().isNotFound());
        mvc.perform(auth(delete(API + "/customers/" + customerId))).andExpect(status().isOk());
    }

    private double quantity() throws Exception {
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
