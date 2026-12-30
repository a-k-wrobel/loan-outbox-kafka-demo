package com.adwr.loan_service.repository;

import java.util.List;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.transaction.annotation.Transactional;

import com.adwr.loan_service.domain.OutboxEvent;
import com.adwr.loan_service.domain.OutboxStatus;

public interface OutboxEventRepository extends JpaRepository<OutboxEvent, UUID> {

    @Transactional
    @Query(value = """
        WITH selected AS (
            SELECT id
            FROM loan_schema.outbox_events
            WHERE status = 'NEW'
            ORDER BY created_at ASC
            LIMIT 10
            FOR UPDATE SKIP LOCKED
        ),
        claimed AS (
            UPDATE loan_schema.outbox_events AS outbox
            SET status = 'PROCESSING',
                processing_started_at = CURRENT_TIMESTAMP
            FROM selected
            WHERE outbox.id = selected.id
            RETURNING outbox.*
        )
        SELECT * FROM claimed
        """, nativeQuery = true)
    List<OutboxEvent> claimNextBatch();

    @Modifying(clearAutomatically = true)
    @Transactional
    @Query("UPDATE OutboxEvent e SET e.status = :status, e.processingStartedAt = null WHERE e.id = :id")
    int updateStatus(@Param("id") UUID id, @Param("status") OutboxStatus status);

    @Modifying(clearAutomatically = true)
    @Transactional
    @Query(value = """
        UPDATE loan_schema.outbox_events
        SET status = 'NEW',
            processing_started_at = NULL
        WHERE status = 'PROCESSING'
          AND (processing_started_at IS NULL
               OR processing_started_at < CURRENT_TIMESTAMP - INTERVAL '5 minutes')
        """, nativeQuery = true)
    int requeueStaleProcessingEvents();

}
