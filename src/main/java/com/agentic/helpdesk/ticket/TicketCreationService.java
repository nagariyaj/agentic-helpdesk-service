
package com.agentic.helpdesk.ticket;

import com.agentic.helpdesk.api.dto.CreateTicketRequest;

import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.AnonymousAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;

import java.util.UUID;

@Service
public class TicketCreationService {

    private static final String ROLE_EMPLOYEE = "ROLE_EMPLOYEE";
    private static final String ROLE_SUPPORT_ENGINEER = "ROLE_SUPPORT_ENGINEER";

    private final TicketCreationTransactionService transactionService;
    private final IdempotencyConflictRecoveryService recoveryService;

    public TicketCreationService(
            TicketCreationTransactionService transactionService,
            IdempotencyConflictRecoveryService recoveryService
    ) {
        this.transactionService = transactionService;
        this.recoveryService = recoveryService;
    }

    public TicketCreationResult create(
            CreateTicketRequest request,
            UUID idempotencyKey
    ) {
        Authentication authentication =
                SecurityContextHolder.getContext().getAuthentication();

        if (authentication == null
                || !authentication.isAuthenticated()
                || authentication instanceof AnonymousAuthenticationToken) {
            throw new AccessDeniedException("Authentication is required");
        }

        boolean hasCreationRole = authentication.getAuthorities().stream()
                .map(GrantedAuthority::getAuthority)
                .anyMatch(role -> ROLE_EMPLOYEE.equals(role)
                        || ROLE_SUPPORT_ENGINEER.equals(role));
        if (!hasCreationRole) {
            throw new AccessDeniedException(
                    "Insufficient role to create tickets"
            );
        }

        String username = authentication.getName();
        String payloadHash = TicketPayloadHasher.hash(request);

        try {
            return transactionService.create(request, idempotencyKey);
        } catch (DataIntegrityViolationException exception) {
            return recoveryService.recover(
                    idempotencyKey,
                    username,
                    payloadHash
            ).orElseThrow(() -> exception);
        }
    }
}
