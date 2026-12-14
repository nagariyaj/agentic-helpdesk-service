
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
                "WiFi",
                "No network",
                "NETWORK",
                "HIGH"
        );

        assertEquals(
                "f2feb160cc3514ef9a359176b1f1f066e0593f3e4f9bd33cd47e49b165f9d986",
                TicketPayloadHasher.hash(request)
        );
    }

    @Test
    void unicodePayloadShouldMatchApprovedHashVector() {
        var request = new CreateTicketRequest(
                "Café",
                "Réseau indisponible",
                "NETWORK",
                "HIGH"
        );

        assertEquals(
                "04d54c3d09354cf9ce42636b2c251c7917d1e764ded3396f77beb58b747a5013",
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
