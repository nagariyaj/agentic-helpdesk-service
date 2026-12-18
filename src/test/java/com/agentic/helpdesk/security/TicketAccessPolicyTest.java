
package com.agentic.helpdesk.security;

import com.agentic.helpdesk.entity.Employee;
import com.agentic.helpdesk.entity.Ticket;
import com.agentic.helpdesk.entity.TicketCategory;
import com.agentic.helpdesk.entity.TicketPriority;
import com.agentic.helpdesk.entity.TicketStatus;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.util.ReflectionTestUtils;

import java.time.Instant;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class TicketAccessPolicyTest {

    private final TicketAccessPolicy accessPolicy =
            new TicketAccessPolicy();

    @AfterEach
    void clearSecurityContext() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void employeeCanAccessOwnTicket() {
        Employee employee = employee(17L, "jane");
        authenticate(17L, "jane", "ROLE_EMPLOYEE");

        assertThat(accessPolicy.canAccess(ticket(employee))).isTrue();
    }

    @Test
    void employeeCannotAccessAnotherEmployeesTicket() {
        Employee requester = employee(18L, "john");
        authenticate(17L, "jane", "ROLE_EMPLOYEE");

        assertThat(accessPolicy.canAccess(ticket(requester))).isFalse();
    }

    @Test
    void supportEngineerCanAccessAnotherEmployeesTicket() {
        Employee requester = employee(18L, "john");
        authenticate(17L, "jane", "ROLE_SUPPORT_ENGINEER");

        assertThat(accessPolicy.canAccess(ticket(requester))).isTrue();
    }

    @Test
    void rejectsAuthenticatedUsersWithoutAnApprovedRole() {
        Employee employee = employee(17L, "jane");
        authenticate(17L, "jane", "ROLE_ADMIN");

        assertThatThrownBy(() -> accessPolicy.canAccess(ticket(employee)))
                .isInstanceOf(AccessDeniedException.class);
    }

    @Test
    void rejectsAuthenticationWithoutCustomPrincipal() {
        SecurityContextHolder.getContext().setAuthentication(
                UsernamePasswordAuthenticationToken.authenticated(
                        "jane",
                        "ignored",
                        List.of(new SimpleGrantedAuthority("ROLE_EMPLOYEE"))
                )
        );

        Employee employee = employee(17L, "jane");

        assertThatThrownBy(() -> accessPolicy.canAccess(ticket(employee)))
                .isInstanceOf(AccessDeniedException.class);
    }

    private static void authenticate(
            Long employeeId,
            String username,
            String role
    ) {
        HelpdeskUserPrincipal principal = new HelpdeskUserPrincipal(
                employeeId,
                username,
                "not-used",
                true,
                List.of(new SimpleGrantedAuthority(role))
        );

        SecurityContextHolder.getContext().setAuthentication(
                UsernamePasswordAuthenticationToken.authenticated(
                        principal,
                        "ignored",
                        principal.getAuthorities()
                )
        );
    }

    private static Employee employee(long id, String username) {
        Employee employee = new Employee(
                username,
                "EMP-" + id,
                "not-used-by-policy",
                true,
                Instant.parse("2026-01-01T00:00:00Z")
        );

        ReflectionTestUtils.setField(employee, "id", id);
        return employee;
    }

    private static Ticket ticket(Employee requester) {
        return new Ticket(
                "HD-2026-000001",
                requester,
                "Subject",
                "Description",
                TicketCategory.HARDWARE,
                TicketPriority.MEDIUM,
                TicketStatus.OPEN,
                Instant.parse("2026-01-01T00:00:00Z"),
                Instant.parse("2026-01-01T00:00:00Z")
        );
    }
}
