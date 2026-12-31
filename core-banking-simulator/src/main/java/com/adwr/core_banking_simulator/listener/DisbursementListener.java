package com.adwr.core_banking_simulator.listener;

import java.util.Optional;
import java.util.stream.Collectors;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.kafka.support.KafkaHeaders;
import org.springframework.messaging.handler.annotation.Header;
import org.springframework.messaging.handler.annotation.Payload;
import org.springframework.stereotype.Component;

import com.adwr.core_banking_simulator.domain.OutboxEvent;
import com.adwr.core_banking_simulator.error.ValidationException;
import com.adwr.core_banking_simulator.event.DisbursementRequestedEvent;
import com.adwr.core_banking_simulator.event.DisbursementResultEvent;
import com.adwr.core_banking_simulator.repository.OutboxEventRepository;
import com.adwr.core_banking_simulator.service.CoreBankingService;

import jakarta.validation.Validator;
import tools.jackson.databind.ObjectMapper;

@Component
public class DisbursementListener {

    private static final Logger log = LoggerFactory.getLogger(DisbursementListener.class);

    private final ObjectMapper objectMapper;
    private final Validator validator;
    private final CoreBankingService coreBankingService;
    private final OutboxEventRepository outboxEventRepository;

    public DisbursementListener(ObjectMapper objectMapper, Validator validator, CoreBankingService coreBankingService, OutboxEventRepository outboxEventRepository) {
        this.objectMapper = objectMapper;
        this.validator = validator;
        this.coreBankingService = coreBankingService;
        this.outboxEventRepository = outboxEventRepository;
    }

    @KafkaListener(topics = "loan-disbursements", groupId = "core-banking-group")
    public void onDisbursementRequested(
            @Header(KafkaHeaders.RECEIVED_KEY) String loanIdKey,
            @Payload String payload) {
        log.info("Received disbursement event: {}", payload);
        var eventOpt = obtainEvent(loanIdKey, payload);
        if (eventOpt.isPresent()) {
            coreBankingService.processDisbursement(eventOpt.get());
        }
    }

    private Optional<DisbursementRequestedEvent> obtainEvent(String loanIdKey, String payload) {
        try {
            var event = objectMapper.readValue(payload, DisbursementRequestedEvent.class);
            var violations = validator.validate(event);
            if (!violations.isEmpty()) {
                throw new ValidationException(event, violations);
            }
            return Optional.of(event);
        } catch (ValidationException e) {
            var event = e.getEvent();
            var failureReason = e.getViolations().stream()
                    .map(violation -> violation.getPropertyPath() + ": " + violation.getMessage())
                    .sorted()
                    .collect(Collectors.joining("; "));
            log.warn("Rejecting disbursement event for transaction {}: {}", event.transactionId(), failureReason);
            var eventResult = new DisbursementResultEvent(event.transactionId(), event.loanId(), false, failureReason);

            outboxEventRepository.save(new OutboxEvent(Long.valueOf(loanIdKey), objectMapper.writeValueAsString(eventResult)));
        } catch (Exception e) {
            log.error("Failed to receive disbursement event for loan key {}", loanIdKey, e);
            var eventResult = new DisbursementResultEvent(null, Long.valueOf(loanIdKey), false, "Error occured during document event receiving.");
            outboxEventRepository.save(new OutboxEvent(Long.valueOf(loanIdKey), objectMapper.writeValueAsString(eventResult)));
        }
        return Optional.empty();
    }
}
