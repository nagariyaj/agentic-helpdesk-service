package com.agentic.helpdesk.security;

import com.agentic.helpdesk.entity.Employee;
import com.agentic.helpdesk.entity.EmployeeRole;
import com.agentic.helpdesk.entity.Role;
import com.agentic.helpdesk.repository.EmployeeRepository;
import com.agentic.helpdesk.repository.EmployeeRoleRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class HelpdeskUserDetailsServiceTest {

    @Mock
    private EmployeeRepository employeeRepository;

    @Mock
    private EmployeeRoleRepository employeeRoleRepository;

    @InjectMocks
    private HelpdeskUserDetailsService userDetailsService;

    @Test
    void loadsEnabledEmployeeWithOnlySupportedPersistedRoles() {
        Employee employee = employee(17L, true);
        EmployeeRole employeeRole = linkFor(employee, new Role("ROLE_EMPLOYEE"));
        EmployeeRole unsupportedRole = linkFor(employee, new Role("ROLE_ADMIN"));
        when(employeeRepository.findByUsername("jane")).thenReturn(Optional.of(employee));
        when(employeeRoleRepository.findAllByEmployeeIdWithRole(17L))
            .thenReturn(List.of(employeeRole, unsupportedRole));

        UserDetails details = userDetailsService.loadUserByUsername("jane");

        verify(employeeRoleRepository).findAllByEmployeeIdWithRole(17L);
        assertThat(details.getUsername()).isEqualTo("jane");
        assertThat(details.getPassword()).isEqualTo("bcrypt-hash");
        assertThat(details.isEnabled()).isTrue();
        assertThat(details.getAuthorities())
            .extracting("authority")
            .containsExactly("ROLE_EMPLOYEE");
    }

    @Test
    void marksDisabledEmployeeAsDisabled() {
        Employee employee = employee(17L, false);
        when(employeeRepository.findByUsername("jane")).thenReturn(Optional.of(employee));
        when(employeeRoleRepository.findAllByEmployeeIdWithRole(17L))
            .thenReturn(List.of(linkFor(employee, new Role("ROLE_EMPLOYEE"))));

        assertThat(userDetailsService.loadUserByUsername("jane").isEnabled()).isFalse();
        verify(employeeRoleRepository).findAllByEmployeeIdWithRole(17L);
    }

    @Test
    void rejectsUnknownEmployee() {
        when(employeeRepository.findByUsername("missing")).thenReturn(Optional.empty());

        assertThatThrownBy(() -> userDetailsService.loadUserByUsername("missing"))
            .isInstanceOf(UsernameNotFoundException.class);
    }

    @Test
    void loadsEmployeeWithoutSupportedPersistedRoleWithNoAuthorities() {
        Employee employee = employee(17L, true);
        when(employeeRepository.findByUsername("jane")).thenReturn(Optional.of(employee));
        when(employeeRoleRepository.findAllByEmployeeIdWithRole(17L))
            .thenReturn(List.of(linkFor(employee, new Role("ROLE_ADMIN"))));

        UserDetails details = userDetailsService.loadUserByUsername("jane");

        assertThat(details.isEnabled()).isTrue();
        assertThat(details.getAuthorities()).isEmpty();
        verify(employeeRoleRepository).findAllByEmployeeIdWithRole(17L);
    }

    private static Employee employee(long id, boolean enabled) {
        Employee employee = new Employee(
            "jane",
            "EMP-17",
            "bcrypt-hash",
            enabled,
            Instant.parse("2026-01-01T00:00:00Z")
        );
        ReflectionTestUtils.setField(employee, "id", id);
        return employee;
    }

    private static EmployeeRole linkFor(Employee employee, Role role) {
        return new EmployeeRole(employee, role);
    }
}
