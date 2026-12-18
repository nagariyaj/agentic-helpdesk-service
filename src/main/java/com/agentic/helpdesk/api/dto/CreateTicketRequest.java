package com.agentic.helpdesk.api.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public record CreateTicketRequest(

        @NotBlank(message = "Subject is required")
        @Size(min = 1, max = 100, message = "Subject must be between 1 and 100 characters")
        String subject,

        @NotBlank(message = "Description is required")
        @Size(min = 1, max = 2000, message = "Description must be between 1 and 2000 characters")
        String description,

        @NotBlank(message = "Category is required")
        @Pattern(
                regexp = "HARDWARE|SOFTWARE|NETWORK|ACCESS_MANAGEMENT|EMAIL_COLLABORATION|OTHER",
                message = "Unsupported ticket category"
        )
        String category,

        @NotBlank(message = "Priority is required")
        @Pattern(
                regexp = "LOW|MEDIUM|HIGH|CRITICAL",
                message = "Unsupported ticket priority"
        )
        String priority

) {
    public CreateTicketRequest {
        subject = trim(subject);
        description = trim(description);
        category = normalizeEnum(category);
        priority = normalizeEnum(priority);
    }

    private static String trim(String value) {
        return value == null ? null : value.trim();
    }

    private static String normalizeEnum(String value) {
        return value == null ? null : value.trim().toUpperCase(java.util.Locale.ROOT);
    }
}