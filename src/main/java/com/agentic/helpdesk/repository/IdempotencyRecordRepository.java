package com.agentic.helpdesk.repository;

import com.agentic.helpdesk.entity.IdempotencyRecord;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface IdempotencyRecordRepository
    extends JpaRepository<IdempotencyRecord, UUID> {

    Optional<IdempotencyRecord> findByIdempotencyKey(UUID idempotencyKey);

    @Query("select record from IdempotencyRecord record where record.ticket.id = :ticketId")
    Optional<IdempotencyRecord> findByTicketId(@Param("ticketId") Long ticketId);

    List<IdempotencyRecord> findByMetadataRetainUntilLessThanEqual(Instant metadataRetainUntil);

    @Modifying
    @Transactional
    @Query("delete from IdempotencyRecord record where record.metadataRetainUntil <= :metadataRetainUntil")
    int deleteExpiredMetadataRecords(
        @Param("metadataRetainUntil") Instant metadataRetainUntil
    );
}
