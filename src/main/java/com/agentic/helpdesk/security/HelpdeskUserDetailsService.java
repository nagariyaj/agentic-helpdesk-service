
package com.agentic.helpdesk.security;

import com.agentic.helpdesk.entity.Employee;
import com.agentic.helpdesk.entity.EmployeeRole;
import com.agentic.helpdesk.repository.EmployeeRepository;
import com.agentic.helpdesk.repository.EmployeeRoleRepository;

import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Service
public class HelpdeskUserDetailsService implements UserDetailsService {

    private static final List<String> SUPPORTED_ROLES = List.of(
            "ROLE_EMPLOYEE",
            "ROLE_SUPPORT_ENGINEER"
    );

    private final EmployeeRepository employeeRepository;
    private final EmployeeRoleRepository employeeRoleRepository;

    public HelpdeskUserDetailsService(
            EmployeeRepository employeeRepository,
            EmployeeRoleRepository employeeRoleRepository
    ) {
        this.employeeRepository = employeeRepository;
        this.employeeRoleRepository = employeeRoleRepository;
    }

    @Override
    @Transactional(readOnly = true)
    public UserDetails loadUserByUsername(String username)
            throws UsernameNotFoundException {

        Employee employee = employeeRepository.findByUsername(username)
                .orElseThrow(() ->
                        new UsernameNotFoundException(
                                "Invalid username or password"
                        )
                );

        List<SimpleGrantedAuthority> authorities =
                employeeRoleRepository
                        .findAllByEmployeeIdWithRole(employee.getId())
                        .stream()
                        .map(EmployeeRole::getRole)
                        .map(role -> role.getName())
                        .filter(SUPPORTED_ROLES::contains)
                        .distinct()
                        .map(SimpleGrantedAuthority::new)
                        .toList();

        if (authorities.isEmpty()) {
            throw new UsernameNotFoundException(
                    "Invalid username or password"
            );
        }

        return new HelpdeskUserPrincipal(
                employee.getId(),
                employee.getUsername(),
                employee.getPasswordHash(),
                employee.isEnabled(),
                authorities
        );
    }
}
