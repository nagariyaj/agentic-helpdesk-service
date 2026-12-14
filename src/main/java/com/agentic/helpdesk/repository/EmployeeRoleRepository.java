package com.agentic.helpdesk.repository;

import com.agentic.helpdesk.entity.EmployeeRole;
import com.agentic.helpdesk.entity.EmployeeRoleId;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;

public interface EmployeeRoleRepository
    extends JpaRepository<EmployeeRole, EmployeeRoleId> {

    @Query("""
        select employeeRole
        from EmployeeRole employeeRole
        join fetch employeeRole.role
        where employeeRole.employee.id = :employeeId
        """)
    List<EmployeeRole> findAllByEmployeeIdWithRole(@Param("employeeId") Long employeeId);
}
