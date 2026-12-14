package com.agentic.helpdesk.api.dto;

import jakarta.validation.Validation;
import jakarta.validation.Validator;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class CreateTicketRequestTest {

    private Validator validator;

    @BeforeEach
    void setUp() {
        validator = Validation.buildDefaultValidatorFactory().getValidator();
    }

    @Test
    void shouldNormalizeValidRequest() {
        CreateTicketRequest request = new CreateTicketRequest(
                "  Laptop issue  ",
                "  Laptop is not starting.\nPlease investigate.  ",
                "hardware",
                "high"
        );

        assertThat(request.subject()).isEqualTo("Laptop issue");
        assertThat(request.description())
                .isEqualTo("Laptop is not starting.\nPlease investigate.");
        assertThat(request.category()).isEqualTo("HARDWARE");
        assertThat(request.priority()).isEqualTo("HIGH");

        assertThat(validator.validate(request)).isEmpty();
    }

    @Test
    void shouldRejectBlankFields() {
        CreateTicketRequest request = new CreateTicketRequest(
                "   ", "   ", "   ", "   "
        );

        assertThat(validator.validate(request))
                .extracting(violation -> violation.getPropertyPath().toString())
                .containsExactlyInAnyOrder(
                        "subject", "subject",
                        "description", "description",
                        "category", "category",
                        "priority", "priority"
                );
    }

    @Test
    void shouldRejectUnsupportedCategoryAndPriority() {
        CreateTicketRequest request = new CreateTicketRequest(
                "Laptop issue",
                "Laptop is not starting",
                "INVALID",
                "URGENT"
        );

        assertThat(validator.validate(request)).hasSize(2);
    }

    @Test
    void shouldValidateLengthAfterTrimming() {
        CreateTicketRequest request = new CreateTicketRequest(
                "  " + "A".repeat(100) + "  ",
                "  " + "D".repeat(2000) + "  ",
                "SOFTWARE",
                "MEDIUM"
        );

        assertThat(validator.validate(request)).isEmpty();
    }

    @Test
    void shouldRejectValuesExceedingMaximumLength() {
        CreateTicketRequest request = new CreateTicketRequest(
                "A".repeat(101),
                "D".repeat(2001),
                "SOFTWARE",
                "MEDIUM"
        );

        assertThat(validator.validate(request)).hasSize(2);
    }
}