
package com.agentic.helpdesk.ticket;

import com.agentic.helpdesk.repository.TicketIdSequenceRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Instant;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class TicketIdGeneratorTest {

    @Mock
    private TicketIdSequenceRepository sequenceRepository;

    private TicketIdGenerator ticketIdGenerator;

    @BeforeEach
    void setUp() {
        ticketIdGenerator = new TicketIdGenerator(sequenceRepository);
    }

    @Test
    void shouldGenerateTicketIdInApprovedFormat() {
        Instant timestamp = Instant.parse("2026-12-14T10:00:00Z");

        when(sequenceRepository.nextValue(2026)).thenReturn(42L);

        String ticketId = ticketIdGenerator.generate(timestamp);

        assertEquals("HD-2026-000042", ticketId);
        verify(sequenceRepository).nextValue(2026);
    }

    @Test
    void shouldUseUtcYearForTicketId() {
        Instant timestamp = Instant.parse("2026-12-31T23:30:00Z");

        when(sequenceRepository.nextValue(2026)).thenReturn(1L);

        String ticketId = ticketIdGenerator.generate(timestamp);

        assertEquals("HD-2026-000001", ticketId);
        verify(sequenceRepository).nextValue(2026);
        verify(sequenceRepository, never()).nextValue(2027);
    }

    @Test
    void shouldSupportMaximumValidSequenceValue() {
        Instant timestamp = Instant.parse("2026-12-14T10:00:00Z");

        when(sequenceRepository.nextValue(2026)).thenReturn(999999L);

        assertEquals(
                "HD-2026-999999",
                ticketIdGenerator.generate(timestamp)
        );
    }

    @Test
    void shouldRejectSequenceValueAboveMaximum() {
        Instant timestamp = Instant.parse("2026-12-14T10:00:00Z");

        when(sequenceRepository.nextValue(2026)).thenReturn(1000000L);

        assertThrows(
                TicketIdGenerationException.class,
                () -> ticketIdGenerator.generate(timestamp)
        );
    }

    @Test
    void shouldRejectZeroSequenceValue() {
        Instant timestamp = Instant.parse("2026-12-14T10:00:00Z");

        when(sequenceRepository.nextValue(2026)).thenReturn(0L);

        assertThrows(
                TicketIdGenerationException.class,
                () -> ticketIdGenerator.generate(timestamp)
        );
    }

    @Test
    void shouldRejectNegativeSequenceValue() {
        Instant timestamp = Instant.parse("2026-12-14T10:00:00Z");

        when(sequenceRepository.nextValue(2026)).thenReturn(-1L);

        assertThrows(
                TicketIdGenerationException.class,
                () -> ticketIdGenerator.generate(timestamp)
        );
    }

    @Test
    void shouldRejectYearOutsideFourDigitRange() {
        Instant timestamp = Instant.parse("+10000-01-01T00:00:00Z");

        assertThrows(
                IllegalArgumentException.class,
                () -> ticketIdGenerator.generate(timestamp)
        );

        verifyNoInteractions(sequenceRepository);
    }

    @Test
    void shouldRejectNullTimestamp() {
        assertThrows(
                NullPointerException.class,
                () -> ticketIdGenerator.generate(null)
        );

        verifyNoInteractions(sequenceRepository);
    }
}
