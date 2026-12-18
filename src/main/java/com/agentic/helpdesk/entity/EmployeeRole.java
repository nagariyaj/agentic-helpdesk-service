
package com.agentic.helpdesk.entity;

import jakarta.persistence.EmbeddedId;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.MapsId;
import jakarta.persistence.Table;

import java.util.Objects;

@Entity
@Table(name = "employee_role")
public class EmployeeRole {

    @EmbeddedId
    private EmployeeRoleId id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @MapsId("employeeId")
    @JoinColumn(name = "employee_id", nullable = false)
    private Employee employee;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @MapsId("roleId")
    @JoinColumn(name = "role_id", nullable = false)
    private Role role;

    protected EmployeeRole() {
    }

    public EmployeeRole(Employee employee, Role role) {
        this.employee = Objects.requireNonNull(employee, "Employee must not be null");
        this.role = Objects.requireNonNull(role, "Role must not be null");

        this.id = new EmployeeRoleId(
                employee.getId(),
                role.getId()
        );
    }

    public EmployeeRoleId getId() {
        return id;
    }

    public Employee getEmployee() {
        return employee;
    }

    public Role getRole() {
        return role;
    }
}
