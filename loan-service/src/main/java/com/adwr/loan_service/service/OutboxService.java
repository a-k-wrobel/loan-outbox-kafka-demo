package com.adwr.loan_service.service;

import java.util.concurrent.TimeUnit;

import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;

import com.adwr.loan_service.domain.OutboxEvent;
import com.adwr.loan_service.repository.OutboxEventRepository;

@Service
public class OutboxService {

    private final OutboxEventRepository eventRepository;
    private final KafkaTemplate<String, String> template;

    public OutboxService(OutboxEventRepository eventRepository, KafkaTemplate<String, String> template) {
        this.eventRepository = eventRepository;
        this.template = template;
    }

    @Scheduled(fixedDelay = 3000)
    public void scheduleOutboxEvent() {
        for (OutboxEvent event : eventRepository.claimNextBatch()) {
            try {
                template.send("loan-disbursements", event.getLoanId().toString(), event.getPayload()).get(5, TimeUnit.SECONDS);
                eventRepository.markAsSent(event.getId());
            } catch (Exception e) {
                eventRepository.rollback(event.getId());
            }

        }

    }

}
