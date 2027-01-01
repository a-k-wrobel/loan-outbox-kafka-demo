package com.adwr.core_banking_simulator.listener;

import java.util.stream.Collectors;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.kafka.annotation.BackOff;
import org.springframework.kafka.annotation.DltHandler;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.kafka.annotation.RetryableTopic;
import org.springframework.kafka.support.KafkaHeaders;
import org.springframework.messaging.handler.annotation.Header;
import org.springframework.messaging.handler.annotation.Payload;
import org.springframework.stereotype.Component;

import com.adwr.core_banking_simulator.domain.OutboxEvent;
import com.adwr.core_banking_simulator.error.ValidationException;
import com.adwr.core_banking_simulator.event.DisbursementRequestedEvent;
import com.adwr.core_banking_simulator.service.CoreBankingService;

import jakarta.validation.Validator;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.ObjectMapper;

@Component
public class DisbursementListener {

    private static final Logger log = LoggerFactory.getLogger(DisbursementListener.class);

    private final ObjectMapper objectMapper;
    private final Validator validator;
    private final CoreBankingService coreBankingService;

    public DisbursementListener(ObjectMapper objectMapper, Validator validator, CoreBankingService coreBankingService) {
        this.objectMapper = objectMapper;
        this.validator = validator;
        this.coreBankingService = coreBankingService;
    }

    @RetryableTopic(
            attempts = "3",
            backOff = @BackOff(delay = 1000, multiplier = 2.0),
            dltTopicSuffix = "-dlt",
            exclude = {JacksonException.class, ValidationException.class}
    )
    @KafkaListener(topics = "loan-disbursements", groupId = "core-banking-group")
    public void onDisbursementRequested(
            @Header(KafkaHeaders.RECEIVED_KEY) String loanIdKey,
            @Payload String payload) {
        log.info("Received disbursement event: {}", payload);
        coreBankingService.processDisbursement(obtainEvent(payload));
    }

    @DltHandler
    public void onDisbursementDeadLetter(
            @Header(KafkaHeaders.RECEIVED_KEY) String loanIdKey,
            @Payload String payload) {
        var event = readDeadLetterEvent(loanIdKey, payload);
        if (event == null) {
            return;
        }

        var violations = validator.validate(event);
        var failureReason = violations.isEmpty()
                ? "Disbursement processing failed after retries."
                : violations.stream()
                        .map(violation -> violation.getPropertyPath() + ": " + violation.getMessage())
                        .sorted()
                        .collect(Collectors.joining("; "));
        coreBankingService.rejectDisbursementAfterRetries(event.transactionId(), event.loanId(), failureReason);
    }

    private DisbursementRequestedEvent obtainEvent(String payload) {
        var event = objectMapper.readValue(payload, DisbursementRequestedEvent.class);
        var violations = validator.validate(event);
        if (!violations.isEmpty()) {
            throw new ValidationException(event, violations);
        }
        return event;
    }

    private DisbursementRequestedEvent readDeadLetterEvent(String loanIdKey, String payload) {
        try {
            var event = objectMapper.readValue(payload, DisbursementRequestedEvent.class);
            if (event.transactionId() == null || event.transactionId().isBlank()) {
                log.error("Cannot correlate dead-letter disbursement with a transaction: loan key {}", loanIdKey);
                return null;
            }
            if (event.loanId() == null || !event.loanId().toString().equals(loanIdKey)) {
                log.error("Cannot correlate dead-letter disbursement with loan key {}: payload loanId={}",
                        loanIdKey, event.loanId());
                return null;
            }
            return event;
        } catch (JacksonException e) {
            log.error("Cannot parse dead-letter disbursement for loan key {}; leaving it in the DLT",
                    loanIdKey, e);
            return null;
        }
    }
}
