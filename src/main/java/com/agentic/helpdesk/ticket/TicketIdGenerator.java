package com.agentic.helpdesk.ticket;

import com.agentic.helpdesk.repository.TicketIdSequenceRepository;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Locale;
import java.util.Objects;

@Service
public class TicketIdGenerator {

    private final TicketIdSequenceRepository sequenceRepository;

    public TicketIdGenerator(
            TicketIdSequenceRepository sequenceRepository) {
        this.sequenceRepository = sequenceRepository;
    }

    public String generate(Instant timestamp) {
        Objects.requireNonNull(timestamp, "Timestamp must not be null");

        int year = timestamp.atZone(ZoneOffset.UTC).getYear();

        if (year < 0 || year > 9999) {
            throw new IllegalArgumentException(
                    "Ticket ID year must contain four digits");
        }

        long sequenceValue = sequenceRepository.nextValue(year);

        if (sequenceValue < 1 || sequenceValue > 999999) {
            throw new TicketIdGenerationException(
                    "Annual ticket ID sequence is exhausted",
                    null);
        }

        return String.format(
                Locale.ROOT,
                "HD-%04d-%06d",
                year,
                sequenceValue
        );
    }
}