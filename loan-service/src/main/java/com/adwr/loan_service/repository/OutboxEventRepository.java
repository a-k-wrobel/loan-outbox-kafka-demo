package com.adwr.loan_service.repository;

import java.util.List;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

import com.adwr.loan_service.domain.OutboxEvent;

import jakarta.transaction.Transactional;

public interface OutboxEventRepository extends JpaRepository<OutboxEvent, UUID> {

    @Transactional
    @Modifying(clearAutomatically = true)
    @Query(value = """
        UPDATE loan_schema.outbox_events
        SET status = 'PROCESSING'
        WHERE id IN (
            SELECT id FROM loan_schema.outbox_events
            WHERE status = 'NEW'
            ORDER BY created_at ASC
            LIMIT 10
        )
        RETURNING *
        """, nativeQuery = true)
    List<OutboxEvent> claimNextBatch();

    @Modifying(clearAutomatically = true)
    @Query("update loan_schema.outbox_events set status = 'NEW' where id = :id")
    void rollback(UUID id);

    @Modifying(clearAutomatically = true)
    @Query("update loan_schema.outbox_events set status = 'SENT' where id = :id")
    void markAsSent(UUID id);

}
