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

/** Customers, invoices (numbering, totals, tax), payments booked as revenue, and budgets. */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class AccountingTests {

    private static final String API = "/api/v1";
    private final LocalDate today = LocalDate.now();

    @Autowired
    private MockMvc mvc;

    @Autowired
    private ObjectMapper objectMapper;

    private String token;
    private long farmId;
    private long customerId;

    @BeforeEach
    void setUp() throws Exception {
        String username = "a" + UUID.randomUUID().toString().substring(0, 8);
        token = data(mvc.perform(json(post(API + "/auth/register"), Map.of("username", username, "email", username + "@example.com",
                "password", "Password123")))).get("accessToken").asText();
        farmId = data(mvc.perform(json(auth(post(API + "/farms")), Map.of("name", "Sales farm", "location", "Battambang")))).get("farmId").asLong();
        customerId = data(mvc.perform(json(auth(post(API + "/customers")), Map.of("name", "Rice Mill Co", "customerType", "PROCESSOR")))
                .andExpect(status().isCreated())).get("customerId").asLong();
    }

    @Test
    void invoicesAreNumberedAndTotalledWithTax() throws Exception {
        JsonNode first = invoice(10);
        assertThat(first.get("invoiceNumber").asText()).isEqualTo("INV-0001");
        long id = first.get("invoiceId").asLong();
        item(id, "Paddy rice", 1000, 0.35);
        item(id, "Delivery", 1, 50);
        JsonNode totals = data(mvc.perform(auth(get(API + "/invoices/" + id))));
        assertThat(totals.get("subtotal").asDouble()).isEqualTo(400);
        assertThat(totals.get("taxAmount").asDouble()).isEqualTo(40);
        assertThat(totals.get("total").asDouble()).isEqualTo(440);
        assertThat(totals.get("balanceDue").asDouble()).isEqualTo(440);
        assertThat(invoice(0).get("invoiceNumber").asText()).isEqualTo("INV-0002");
        // Numbers are unique
        mvc.perform(json(auth(post(API + "/invoices")), Map.of("farmId", farmId, "customerId", customerId, "issueDate", today.toString(),
                "invoiceNumber", "INV-0001"))).andExpect(status().isConflict());
    }

    @Test
    void paymentsSettleTheInvoiceAndAreBookedAsRevenue() throws Exception {
        long id = invoice(0).get("invoiceId").asLong();
        mvc.perform(json(auth(post(API + "/payments")), Map.of("invoiceId", id, "paymentDate", today.toString(), "amount", 10)))
                .andExpect(status().isBadRequest()); // nothing to pay yet
        item(id, "Paddy rice", 1000, 0.3);

        long p1 = data(mvc.perform(json(auth(post(API + "/payments")), Map.of("invoiceId", id, "paymentDate", today.toString(), "amount", 100,
                "method", "BANK_TRANSFER"))).andExpect(status().isCreated())).get("paymentId").asLong();
        JsonNode partial = data(mvc.perform(auth(get(API + "/invoices/" + id))));
        assertThat(partial.get("status").asText()).isEqualTo("PARTIALLY_PAID");
        assertThat(partial.get("balanceDue").asDouble()).isEqualTo(200);
        long revenueId = data(mvc.perform(auth(get(API + "/payments/" + p1)))).get("revenueId").asLong();
        JsonNode revenue = data(mvc.perform(auth(get(API + "/revenue/" + revenueId))).andExpect(status().isOk()));
        assertThat(revenue.get("revenueAmount").asDouble()).isEqualTo(100);
        assertThat(revenue.get("productName").asText()).isEqualTo("Invoice INV-0001 payment");

        // Overpaying is refused; the rest settles it
        mvc.perform(json(auth(post(API + "/payments")), Map.of("invoiceId", id, "paymentDate", today.toString(), "amount", 250)))
                .andExpect(status().isBadRequest());
        mvc.perform(json(auth(post(API + "/payments")), Map.of("invoiceId", id, "paymentDate", today.toString(), "amount", 200)))
                .andExpect(status().isCreated());
        assertThat(data(mvc.perform(auth(get(API + "/invoices/" + id)))).get("status").asText()).isEqualTo("PAID");
        // Status can't be faked, and a paid invoice can't be cancelled
        mvc.perform(json(auth(put(API + "/invoices/" + id)), Map.of("farmId", farmId, "customerId", customerId, "issueDate", today.toString(),
                "status", "CANCELLED"))).andExpect(status().isBadRequest());

        // Removing a payment reopens it and removes its revenue
        mvc.perform(auth(delete(API + "/payments/" + p1))).andExpect(status().isOk());
        assertThat(data(mvc.perform(auth(get(API + "/invoices/" + id)))).get("status").asText()).isEqualTo("PARTIALLY_PAID");
        mvc.perform(auth(get(API + "/revenue/" + revenueId))).andExpect(status().isNotFound());

        // Deleting the invoice removes the remaining payment's revenue too
        mvc.perform(auth(delete(API + "/invoices/" + id))).andExpect(status().isOk());
        assertThat(data(mvc.perform(auth(get(API + "/revenue")))).size()).isZero();
    }

    @Test
    void customersWithInvoicesStayAndBudgetsCheckTheirPeriod() throws Exception {
        invoice(0);
        mvc.perform(auth(delete(API + "/customers/" + customerId))).andExpect(status().isBadRequest());
        mvc.perform(json(auth(post(API + "/budgets")), Map.of("farmId", farmId, "name", "Fertilizer 2027", "budgetType", "EXPENSE",
                "category", "Fertilizer", "periodStart", today.toString(), "periodEnd", today.plusMonths(6).toString(), "plannedAmount", 500)))
                .andExpect(status().isCreated());
        mvc.perform(json(auth(post(API + "/budgets")), Map.of("farmId", farmId, "name", "Bad", "budgetType", "EXPENSE",
                "periodStart", today.toString(), "periodEnd", today.minusDays(1).toString(), "plannedAmount", 5))).andExpect(status().isBadRequest());
        mvc.perform(auth(delete(API + "/farms/" + farmId))).andExpect(status().isOk());
        mvc.perform(auth(delete(API + "/customers/" + customerId))).andExpect(status().isOk());
    }

    // ---------- helpers ----------

    private JsonNode invoice(double taxRate) throws Exception {
        return data(mvc.perform(json(auth(post(API + "/invoices")), Map.of("farmId", farmId, "customerId", customerId,
                "issueDate", today.toString(), "dueDate", today.plusDays(30).toString(), "taxRate", taxRate))).andExpect(status().isCreated()));
    }

    private void item(long invoiceId, String description, double quantity, double price) throws Exception {
        mvc.perform(json(auth(post(API + "/invoiceItems")), Map.of("invoiceId", invoiceId, "description", description,
                "quantity", quantity, "unitPrice", price))).andExpect(status().isCreated());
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
