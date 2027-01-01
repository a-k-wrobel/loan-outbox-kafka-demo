package com.adwr.core_banking_simulator.repository;

import java.util.List;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.transaction.annotation.Transactional;

import com.adwr.core_banking_simulator.domain.OutboxEvent;
import com.adwr.core_banking_simulator.domain.OutboxStatus;

public interface OutboxEventRepository extends JpaRepository<OutboxEvent, UUID> {

    @Transactional
    @Query(value = """
        WITH selected AS (
            SELECT id
            FROM core_schema.outbox_events
            WHERE status = 'NEW'
            ORDER BY created_at ASC
            LIMIT 10
            FOR UPDATE SKIP LOCKED
        ),
        claimed AS (
            UPDATE core_schema.outbox_events AS outbox
            SET status = 'PROCESSING',
                processing_started_at = CURRENT_TIMESTAMP
            FROM selected
            WHERE outbox.id = selected.id
            RETURNING outbox.*
        )
        SELECT * FROM claimed
        """, nativeQuery = true)
    List<OutboxEvent> claimNextBatch();

    @Query(value = """
        SELECT EXISTS (
            SELECT 1
            FROM core_schema.outbox_events
            WHERE CAST(payload AS jsonb) ->> 'transactionId' = :transactionId
              AND CAST(payload AS jsonb) ->> 'success' = 'false'
        )
        """, nativeQuery = true)
    boolean existsFailureResult(@Param("transactionId") String transactionId);

    @Modifying(clearAutomatically = true)
    @Transactional
    @Query("UPDATE OutboxEvent e SET e.status = :status, e.processingStartedAt = null WHERE e.id = :id")
    int updateStatus(@Param("id") UUID id, @Param("status") OutboxStatus status);

    @Modifying(clearAutomatically = true)
    @Transactional
    @Query(value = """
        UPDATE core_schema.outbox_events
        SET status = 'NEW',
            processing_started_at = NULL
        WHERE status = 'PROCESSING'
          AND (processing_started_at IS NULL
               OR processing_started_at < CURRENT_TIMESTAMP - INTERVAL '5 minutes')
        """, nativeQuery = true)
    int requeueStaleProcessingEvents();

}
