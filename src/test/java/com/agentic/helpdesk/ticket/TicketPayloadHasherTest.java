
package com.agentic.helpdesk.ticket;

import com.agentic.helpdesk.api.dto.CreateTicketRequest;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class TicketPayloadHasherTest {

    @Test
    void samePayloadShouldProduceSameHash() {
        var request1 = new CreateTicketRequest(
                "Laptop issue",
                "Laptop is not starting",
                "HARDWARE",
                "HIGH"
        );

        var request2 = new CreateTicketRequest(
                "Laptop issue",
                "Laptop is not starting",
                "HARDWARE",
                "HIGH"
        );

        assertEquals(
                TicketPayloadHasher.hash(request1),
                TicketPayloadHasher.hash(request2)
        );
    }

    @Test
    void differentPayloadShouldProduceDifferentHash() {
        var request1 = new CreateTicketRequest(
                "Laptop issue",
                "Laptop is not starting",
                "HARDWARE",
                "HIGH"
        );

        var request2 = new CreateTicketRequest(
                "Laptop issue",
                "Laptop is not starting",
                "HARDWARE",
                "MEDIUM"
        );

        assertNotEquals(
                TicketPayloadHasher.hash(request1),
                TicketPayloadHasher.hash(request2)
        );
    }

    @Test
    void normalizedPayloadShouldProduceSameHash() {
        var request1 = new CreateTicketRequest(
                " Laptop issue ",
                "Laptop is not starting ",
                "hardware",
                "high"
        );

        var request2 = new CreateTicketRequest(
                "Laptop issue",
                "Laptop is not starting",
                "HARDWARE",
                "HIGH"
        );

        assertEquals(
                TicketPayloadHasher.hash(request1),
                TicketPayloadHasher.hash(request2)
        );
    }

    @Test
    void delimiterLikeContentShouldNotCauseAmbiguousHashing() {
        var request1 = new CreateTicketRequest(
                "AB",
                "C",
                "HARDWARE",
                "HIGH"
        );

        var request2 = new CreateTicketRequest(
                "A",
                "BC",
                "HARDWARE",
                "HIGH"
        );

        assertNotEquals(
                TicketPayloadHasher.hash(request1),
                TicketPayloadHasher.hash(request2)
        );
    }

    @Test
    void asciiPayloadShouldMatchApprovedHashVector() {
        var request = new CreateTicketRequest(
                "Laptop issue",
                "Laptop is not starting",
                "HARDWARE",
                "HIGH"
        );

        assertEquals(
                "fe353090f652ef3c7d450b4c1591911c27b455ea855e92dba2e4ae26859a5701",
                TicketPayloadHasher.hash(request)
        );
    }

    @Test
    void unicodePayloadShouldMatchApprovedHashVector() {
        var request = new CreateTicketRequest(
                "\u0932\u0948\u092a\u091f\u0949\u092a \u0938\u092e\u0938\u094d\u092f\u093e",
                "Laptop \u0938\u094d\u0915\u094d\u0930\u0940\u0928 \u0915\u093e\u092e \u0928\u0939\u0940\u0902 \u0915\u0930 \u0930\u0939\u0940 \u0939\u0948",
                "HARDWARE",
                "HIGH"
        );

        assertEquals(
                "5a16786437fa1687d1f7889922f8bfe97fa81b4f3654ba2ddf6a566401b5c132",
                TicketPayloadHasher.hash(request)
        );
    }

    @Test
    void shouldRejectNullRequest() {
        assertThrows(
                NullPointerException.class,
                () -> TicketPayloadHasher.hash(null)
        );
    }
}
