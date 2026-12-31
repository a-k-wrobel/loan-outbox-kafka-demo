package com.adwr.core_banking_simulator.service;

import java.util.concurrent.TimeUnit;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;

import com.adwr.core_banking_simulator.domain.OutboxEvent;
import com.adwr.core_banking_simulator.domain.OutboxStatus;
import com.adwr.core_banking_simulator.repository.OutboxEventRepository;

@Service
public class OutboxService {

    private static final Logger log = LoggerFactory.getLogger(OutboxService.class);

    private final OutboxEventRepository eventRepository;
    private final KafkaTemplate<String, String> template;

    public OutboxService(OutboxEventRepository eventRepository, KafkaTemplate<String, String> template) {
        this.eventRepository = eventRepository;
        this.template = template;
    }

    @Scheduled(fixedDelay = 3000)
    public void scheduleOutboxEvent() {
        for (OutboxEvent event : eventRepository.claimNextBatch()) {
            log.info("Claimed outbox event for publishing: eventId={}, loanId={}", event.getId(), event.getLoanId());
            try {
                template.send("loan-disbursement-results", event.getLoanId().toString(), event.getPayload()).get(5, TimeUnit.SECONDS);
                eventRepository.updateStatus(event.getId(), OutboxStatus.SENT);
                log.info("Published outbox event: eventId={}, loanId={}", event.getId(), event.getLoanId());
            } catch (Exception e) {
                eventRepository.updateStatus(event.getId(), OutboxStatus.NEW);
                log.error("Failed to publish outbox event; status reset to NEW: eventId={}, loanId={}",
                        event.getId(), event.getLoanId(), e);
            }

        }

    }

    @Scheduled(fixedRate = 300_000)
    public void requeueStaleProcessingEvents() {
        int requeued = eventRepository.requeueStaleProcessingEvents();
        if (requeued > 0) {
            log.warn("Requeued stale outbox events: count={}", requeued);
        }
    }

}
