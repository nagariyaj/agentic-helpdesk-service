
package com.agentic.helpdesk.integration;

import com.agentic.helpdesk.entity.Employee;
import com.agentic.helpdesk.entity.EmployeeRole;
import com.agentic.helpdesk.entity.Role;
import com.agentic.helpdesk.repository.EmployeeRepository;
import com.agentic.helpdesk.repository.EmployeeRoleRepository;
import com.agentic.helpdesk.repository.RoleRepository;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.MockMvc;

import java.time.Instant;
import java.util.UUID;

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.httpBasic;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@AutoConfigureMockMvc
class TicketControllerIntegrationTest extends PostgreSqlIntegrationTestBase {

    private static final String TEST_PASSWORD = "test-password";

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private EmployeeRepository employeeRepository;

    @Autowired
    private EmployeeRoleRepository employeeRoleRepository;

    @Autowired
    private RoleRepository roleRepository;

    @Autowired
    private PasswordEncoder passwordEncoder;

    private Employee employee;

    @BeforeEach
    void setUp() {
        employee = createEmployeeWithRole("ROLE_EMPLOYEE");
    }

    @Test
    void shouldRejectUnauthenticatedRequest() throws Exception {
        mockMvc.perform(
                        get("/api/v1/tickets/HD-2026-000001")
                                .secure(true)
                )
                .andExpect(status().isUnauthorized())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
                .andExpect(jsonPath("$.status").value(401));
    }

    @Test
    void shouldRejectPlainHttpRequest() throws Exception {
        mockMvc.perform(
                        get("/api/v1/tickets/HD-2026-000001")
                )
                .andExpect(status().is(426))
                .andExpect(jsonPath("$.status").value(426));
    }

    @Test
    void shouldRejectMissingIdempotencyKey() throws Exception {
        mockMvc.perform(
                        post("/api/v1/tickets")
                                .secure(true)
                                .with(httpBasic(employee.getUsername(), TEST_PASSWORD))
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(validRequest())
                )
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400));
    }

    @Test
    void shouldRejectMalformedIdempotencyKey() throws Exception {
        mockMvc.perform(
                        post("/api/v1/tickets")
                                .secure(true)
                                .with(httpBasic(employee.getUsername(), TEST_PASSWORD))
                                .header("Idempotency-Key", "not-a-uuid")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(validRequest())
                )
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400));
    }

    @Test
    void shouldReturnValidationErrorsForInvalidRequest() throws Exception {
        String invalidRequest = """
                {
                    "subject": "   ",
                    "description": "Valid description",
                    "category": "SOFTWARE",
                    "priority": "HIGH"
                }
                """;

        mockMvc.perform(
                        post("/api/v1/tickets")
                                .secure(true)
                                .with(httpBasic(employee.getUsername(), TEST_PASSWORD))
                                .header("Idempotency-Key", UUID.randomUUID().toString())
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(invalidRequest)
                )
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400))
                .andExpect(jsonPath("$.fieldErrors").isArray())
                .andExpect(jsonPath("$.fieldErrors[0].field").value("subject"));
    }

    @Test
    void shouldRejectUnknownJsonProperties() throws Exception {
        String requestWithUnknownProperty = """
                {
                    "subject": "Cannot access application",
                    "description": "Application access is failing.",
                    "category": "SOFTWARE",
                    "priority": "HIGH",
                    "employeeId": 123
                }
                """;

        mockMvc.perform(
                        post("/api/v1/tickets")
                                .secure(true)
                                .with(httpBasic(employee.getUsername(), TEST_PASSWORD))
                                .header("Idempotency-Key", UUID.randomUUID().toString())
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(requestWithUnknownProperty)
                )
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400));
    }

    @Test
    void shouldCreateTicketReplayAndRetrieveIt() throws Exception {
        String key = UUID.randomUUID().toString();

        String location = mockMvc.perform(
                        post("/api/v1/tickets")
                                .secure(true)
                                .with(httpBasic(employee.getUsername(), TEST_PASSWORD))
                                .header("Idempotency-Key", key)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(validRequest())
                )
                .andExpect(status().isCreated())
                .andExpect(header().exists("Location"))
                .andExpect(jsonPath("$.ticketId").exists())
                .andExpect(jsonPath("$.status").value("OPEN"))
                .andReturn()
                .getResponse()
                .getHeader("Location");

        // Retry with the same key and payload.
        mockMvc.perform(
                        post("/api/v1/tickets")
                                .secure(true)
                                .with(httpBasic(employee.getUsername(), TEST_PASSWORD))
                                .header("Idempotency-Key", key)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(validRequest())
                )
                .andExpect(status().isOk())
                .andExpect(header().string("Location", location));

        // Retrieve the created ticket.
        mockMvc.perform(
                        get(location)
                                .secure(true)
                                .with(httpBasic(employee.getUsername(), TEST_PASSWORD))
                )
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.ticketId").exists())
                .andExpect(jsonPath("$.status").value("OPEN"));
    }

    @Test
    void shouldHideAnotherEmployeesTicket() throws Exception {
        String key = UUID.randomUUID().toString();

        String location = mockMvc.perform(
                        post("/api/v1/tickets")
                                .secure(true)
                                .with(httpBasic(employee.getUsername(), TEST_PASSWORD))
                                .header("Idempotency-Key", key)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(validRequest())
                )
                .andExpect(status().isCreated())
                .andReturn()
                .getResponse()
                .getHeader("Location");

        Employee anotherEmployee = createEmployeeWithRole("ROLE_EMPLOYEE");

        mockMvc.perform(
                        get(location)
                                .secure(true)
                                .with(httpBasic(anotherEmployee.getUsername(), TEST_PASSWORD))
                )
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.status").value(404));
    }

    @Test
    void shouldAllowSupportEngineerToRetrieveAnotherEmployeesTicket()
            throws Exception {

        String key = UUID.randomUUID().toString();

        String location = mockMvc.perform(
                        post("/api/v1/tickets")
                                .secure(true)
                                .with(httpBasic(employee.getUsername(), TEST_PASSWORD))
                                .header("Idempotency-Key", key)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(validRequest())
                )
                .andExpect(status().isCreated())
                .andReturn()
                .getResponse()
                .getHeader("Location");

        Employee supportEngineer =
                createEmployeeWithRole("ROLE_SUPPORT_ENGINEER");

        mockMvc.perform(
                        get(location)
                                .secure(true)
                                .with(httpBasic(
                                        supportEngineer.getUsername(),
                                        TEST_PASSWORD
                                ))
                )
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.ticketId").exists())
                .andExpect(jsonPath("$.status").value("OPEN"));
    }

    @Test
    void shouldRejectMalformedTicketId() throws Exception {

        mockMvc.perform(
                        get("/api/v1/tickets/INVALID-TICKET-ID")
                                .secure(true)
                                .with(httpBasic(
                                        employee.getUsername(),
                                        TEST_PASSWORD
                                ))
                )
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400))
                .andExpect(jsonPath("$.error").value("Bad Request"));
    }




    private Employee createEmployeeWithRole(String roleName) {
        Employee savedEmployee = employeeRepository.saveAndFlush(
                new Employee(
                        "employee-" + UUID.randomUUID(),
                        "PUBLIC-" + UUID.randomUUID(),
                        passwordEncoder.encode(TEST_PASSWORD),
                        true,
                        Instant.now()
                )
        );

        Role role = roleRepository.findByName(roleName)
                .orElseThrow(() ->
                        new IllegalStateException("Required role not found: " + roleName));

        employeeRoleRepository.saveAndFlush(
                new EmployeeRole(savedEmployee, role)
        );

        return savedEmployee;
    }

    private String validRequest() {
        return """
                {
                    "subject": "Cannot access application",
                    "description": "Application access is failing for my account.",
                    "category": "ACCESS_MANAGEMENT",
                    "priority": "HIGH"
                }
                """;
    }
}
