
package com.agentic.helpdesk.security;

import com.agentic.helpdesk.entity.Ticket;

import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.AnonymousAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;

import java.util.Objects;

@Component
public class TicketAccessPolicy {

    private static final String ROLE_EMPLOYEE = "ROLE_EMPLOYEE";
    private static final String ROLE_SUPPORT_ENGINEER =
            "ROLE_SUPPORT_ENGINEER";

    public boolean canAccess(Ticket ticket) {

        Authentication authentication =
                SecurityContextHolder.getContext().getAuthentication();

        if (authentication == null
                || !authentication.isAuthenticated()
                || authentication instanceof AnonymousAuthenticationToken) {
            throw new AccessDeniedException(
                    "Authentication is required"
            );
        }

        if (!(authentication.getPrincipal()
                instanceof HelpdeskUserPrincipal principal)) {
            throw new AccessDeniedException(
                    "Invalid authenticated employee principal"
            );
        }

        if (hasAuthority(authentication, ROLE_SUPPORT_ENGINEER)) {
            return true;
        }

        if (hasAuthority(authentication, ROLE_EMPLOYEE)) {
            return Objects.equals(
                    principal.getEmployeeId(),
                    ticket.getRequester().getId()
            );
        }

        throw new AccessDeniedException(
                "Insufficient role to access tickets"
        );
    }

    private static boolean hasAuthority(
            Authentication authentication,
            String authority
    ) {
        return authentication.getAuthorities()
                .stream()
                .map(GrantedAuthority::getAuthority)
                .anyMatch(authority::equals);
    }
}
