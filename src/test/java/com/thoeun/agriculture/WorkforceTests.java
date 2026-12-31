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

/** Employees, attendance, payroll (with its expense), tasks, equipment and maintenance. */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class WorkforceTests {

    private static final String API = "/api/v1";
    private final LocalDate today = LocalDate.now();

    @Autowired
    private MockMvc mvc;

    @Autowired
    private ObjectMapper objectMapper;

    private String token;
    private long farmId;

    @BeforeEach
    void setUp() throws Exception {
        String username = "w" + UUID.randomUUID().toString().substring(0, 8);
        token = data(mvc.perform(json(post(API + "/auth/register"), Map.of("username", username, "email", username + "@example.com",
                "password", "Password123")))).get("accessToken").asText();
        farmId = farm("Work farm");
    }

    @Test
    void payrollIsWorkedOutFromAttendanceAndPayingItRecordsAnExpense() throws Exception {
        long worker = employee(farmId, "Sokha", "DAILY", 20);
        attend(worker, today.minusDays(3), "PRESENT", 8);
        attend(worker, today.minusDays(2), "PRESENT", 8);
        attend(worker, today.minusDays(1), "HALF_DAY", 4);
        attend(worker, today, "ABSENT", 0);
        // One entry per day
        mvc.perform(json(auth(post(API + "/attendance")), Map.of("employeeId", worker, "workDate", today.toString())))
                .andExpect(status().isConflict());

        Map<String, Object> body = new HashMap<>(Map.of("employeeId", worker, "periodStart", today.minusDays(6).toString(),
                "periodEnd", today.toString(), "bonus", 10, "deductions", 5));
        JsonNode payroll = data(mvc.perform(json(auth(post(API + "/payrolls")), body)).andExpect(status().isCreated()));
        long id = payroll.get("payrollId").asLong();
        assertThat(payroll.get("daysWorked").asDouble()).isEqualTo(2.5);
        assertThat(payroll.get("grossPay").asDouble()).isEqualTo(50);
        assertThat(payroll.get("netPay").asDouble()).isEqualTo(55);
        assertThat(payroll.get("expenseId").isNull()).isTrue();

        body.put("status", "PAID");
        JsonNode paid = data(mvc.perform(json(auth(put(API + "/payrolls/" + id)), body)).andExpect(status().isOk()));
        long expenseId = data(mvc.perform(auth(get(API + "/payrolls/" + id)))).get("expenseId").asLong();
        JsonNode expense = data(mvc.perform(auth(get(API + "/expenses/" + expenseId))).andExpect(status().isOk()));
        assertThat(expense.get("amount").asDouble()).isEqualTo(55);
        assertThat(expense.get("expenseType").asText()).isEqualTo("Payroll");
        assertThat(paid.get("paidDate").asText()).isEqualTo(today.toString());

        // Back to draft removes the expense; deductions can't exceed pay
        body.put("status", "DRAFT");
        mvc.perform(json(auth(put(API + "/payrolls/" + id)), body)).andExpect(status().isOk());
        mvc.perform(auth(get(API + "/expenses/" + expenseId))).andExpect(status().isNotFound());
        body.put("deductions", 500);
        mvc.perform(json(auth(put(API + "/payrolls/" + id)), body)).andExpect(status().isBadRequest());

        // Deleting a paid payroll deletes its expense
        body.put("deductions", 0);
        body.put("status", "PAID");
        mvc.perform(json(auth(put(API + "/payrolls/" + id)), body)).andExpect(status().isOk());
        long again = data(mvc.perform(auth(get(API + "/payrolls/" + id)))).get("expenseId").asLong();
        mvc.perform(auth(delete(API + "/payrolls/" + id))).andExpect(status().isOk());
        mvc.perform(auth(get(API + "/expenses/" + again))).andExpect(status().isNotFound());
    }

    @Test
    void hourlyAndMonthlyPay() throws Exception {
        long hourly = employee(farmId, "Dara", "HOURLY", 3);
        attend(hourly, today.minusDays(1), "PRESENT", 8);
        mvc.perform(json(auth(put(API + "/attendance/" + attend(hourly, today, "PRESENT", 6))), Map.of("employeeId", hourly,
                "workDate", today.toString(), "status", "PRESENT", "hoursWorked", 6, "overtimeHours", 2))).andExpect(status().isOk());
        JsonNode p = data(mvc.perform(json(auth(post(API + "/payrolls")), Map.of("employeeId", hourly,
                "periodStart", today.minusDays(1).toString(), "periodEnd", today.toString()))));
        assertThat(p.get("hoursWorked").asDouble()).isEqualTo(16);
        assertThat(p.get("grossPay").asDouble()).isEqualTo(48);

        long monthly = employee(farmId, "Manager", "MONTHLY", 400);
        JsonNode m = data(mvc.perform(json(auth(post(API + "/payrolls")), Map.of("employeeId", monthly,
                "periodStart", today.withDayOfMonth(1).toString(), "periodEnd", today.toString()))));
        assertThat(m.get("grossPay").asDouble()).isEqualTo(400);
        mvc.perform(json(auth(post(API + "/payrolls")), Map.of("employeeId", monthly,
                "periodStart", today.toString(), "periodEnd", today.minusDays(1).toString()))).andExpect(status().isBadRequest());
    }

    @Test
    void tasksStayOnTheirFarmAndRecordCompletion() throws Exception {
        long worker = employee(farmId, "Sokha", "DAILY", 20);
        long otherFarm = farm("Other farm");
        long outsider = employee(otherFarm, "Visitor", "DAILY", 20);
        long fieldId = data(mvc.perform(json(auth(post(API + "/fields")), Map.of("farmId", farmId, "fieldName", "North plot")))).get("fieldId").asLong();

        Map<String, Object> task = new HashMap<>(Map.of("farmId", farmId, "title", "Fix the fence", "employeeId", worker, "fieldId", fieldId));
        JsonNode created = data(mvc.perform(json(auth(post(API + "/workAssignments")), task)).andExpect(status().isCreated()));
        long id = created.get("workAssignmentId").asLong();
        assertThat(created.get("status").asText()).isEqualTo("TODO");
        assertThat(created.get("completedDate").isNull()).isTrue();

        task.put("status", "DONE");
        assertThat(data(mvc.perform(json(auth(put(API + "/workAssignments/" + id)), task))).get("completedDate").asText()).isEqualTo(today.toString());
        task.put("employeeId", outsider);
        mvc.perform(json(auth(put(API + "/workAssignments/" + id)), task)).andExpect(status().isBadRequest());

        // Deleting the employee keeps the task, unassigned
        mvc.perform(auth(delete(API + "/employees/" + worker))).andExpect(status().isOk());
        assertThat(data(mvc.perform(auth(get(API + "/workAssignments/" + id)))).get("employeeId").isNull()).isTrue();
    }

    @Test
    void maintenanceUpdatesTheMachineAndBooksItsCost() throws Exception {
        long tractor = data(mvc.perform(json(auth(post(API + "/equipment")), Map.of("farmId", farmId, "name", "Kubota L4508",
                "equipmentType", "TRACTOR", "hoursUsed", 1200))).andExpect(status().isCreated())).get("equipmentId").asLong();
        Map<String, Object> job = new HashMap<>(Map.of("equipmentId", tractor, "maintenanceDate", today.toString(), "maintenanceType", "SERVICE",
                "cost", 85, "meterReading", 1250, "nextDueDate", today.plusMonths(3).toString(), "description", "Oil change"));
        JsonNode record = data(mvc.perform(json(auth(post(API + "/maintenance")), job)).andExpect(status().isCreated()));
        long recordId = record.get("maintenanceId").asLong();
        JsonNode machine = data(mvc.perform(auth(get(API + "/equipment/" + tractor))));
        assertThat(machine.get("hoursUsed").asDouble()).isEqualTo(1250);
        assertThat(machine.get("nextServiceDate").asText()).isEqualTo(today.plusMonths(3).toString());
        long expenseId = data(mvc.perform(auth(get(API + "/maintenance/" + recordId)))).get("expenseId").asLong();
        assertThat(data(mvc.perform(auth(get(API + "/expenses/" + expenseId)))).get("amount").asDouble()).isEqualTo(85);

        // A lower reading doesn't wind the meter back; a free job drops the expense
        job.put("meterReading", 900);
        job.remove("cost");
        mvc.perform(json(auth(put(API + "/maintenance/" + recordId)), job)).andExpect(status().isOk());
        assertThat(data(mvc.perform(auth(get(API + "/equipment/" + tractor)))).get("hoursUsed").asDouble()).isEqualTo(1250);
        mvc.perform(auth(get(API + "/expenses/" + expenseId))).andExpect(status().isNotFound());
    }

    @Test
    void deletingAFarmRemovesItsWorkforceAndMachinery() throws Exception {
        long worker = employee(farmId, "Sokha", "DAILY", 20);
        attend(worker, today, "PRESENT", 8);
        mvc.perform(json(auth(post(API + "/payrolls")), Map.of("employeeId", worker, "periodStart", today.toString(),
                "periodEnd", today.toString(), "status", "PAID"))).andExpect(status().isCreated());
        long fieldId = data(mvc.perform(json(auth(post(API + "/fields")), Map.of("farmId", farmId, "fieldName", "Plot")))).get("fieldId").asLong();
        mvc.perform(json(auth(post(API + "/workAssignments")), Map.of("farmId", farmId, "title", "Weed the plot", "employeeId", worker,
                "fieldId", fieldId))).andExpect(status().isCreated());
        long tractor = data(mvc.perform(json(auth(post(API + "/equipment")), Map.of("farmId", farmId, "name", "Tractor")))).get("equipmentId").asLong();
        mvc.perform(json(auth(post(API + "/maintenance")), Map.of("equipmentId", tractor, "maintenanceDate", today.toString(), "cost", 10)))
                .andExpect(status().isCreated());

        mvc.perform(auth(delete(API + "/farms/" + farmId))).andExpect(status().isOk());
        mvc.perform(auth(get(API + "/employees/" + worker))).andExpect(status().isNotFound());
        mvc.perform(auth(get(API + "/equipment/" + tractor))).andExpect(status().isNotFound());
    }

    // ---------- helpers ----------

    private long farm(String name) throws Exception {
        return data(mvc.perform(json(auth(post(API + "/farms")), Map.of("name", name, "location", "Kandal")))).get("farmId").asLong();
    }

    private long employee(long farm, String name, String payType, double rate) throws Exception {
        return data(mvc.perform(json(auth(post(API + "/employees")), Map.of("farmId", farm, "fullName", name, "payType", payType,
                "payRate", rate))).andExpect(status().isCreated())).get("employeeId").asLong();
    }

    private long attend(long employee, LocalDate date, String status, double hours) throws Exception {
        return data(mvc.perform(json(auth(post(API + "/attendance")), Map.of("employeeId", employee, "workDate", date.toString(),
                "status", status, "hoursWorked", hours))).andExpect(status().isCreated())).get("attendanceId").asLong();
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
