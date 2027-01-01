package com.adwr.loan_service.listener;

import java.util.Optional;
import java.util.stream.Collectors;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.kafka.annotation.BackOff;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.kafka.annotation.RetryableTopic;
import org.springframework.kafka.support.KafkaHeaders;
import org.springframework.messaging.handler.annotation.Header;
import org.springframework.messaging.handler.annotation.Payload;
import org.springframework.stereotype.Component;

import com.adwr.loan_service.error.ValidationException;
import com.adwr.loan_service.event.DisbursementResultEvent;
import com.adwr.loan_service.service.LoanService;

import jakarta.validation.Validator;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.ObjectMapper;

@Component
public class DisbursementResultListener {

    private static final Logger log = LoggerFactory.getLogger(DisbursementResultListener.class);

    private final ObjectMapper objectMapper;
    private final Validator validator;
    private final LoanService loanService;

    public DisbursementResultListener(ObjectMapper objectMapper, Validator validator, LoanService loanService) {
        this.objectMapper = objectMapper;
        this.validator = validator;
        this.loanService = loanService;
    }

    @RetryableTopic(
            attempts = "3",
            backOff = @BackOff(delay = 1000, multiplier = 2.0),
            dltTopicSuffix = "-dlt",
            exclude = {ValidationException.class, JacksonException.class}
    )
    @KafkaListener(topics = "loan-disbursement-results", groupId = "loan-service-group")
    public void onDisbursementResult(
            @Header(KafkaHeaders.RECEIVED_KEY) String loanIdKey,
            @Payload String payload) {
        log.info("Received disbursement result event: {}", payload);
        var eventOpt = obtainEvent(loanIdKey, payload);
        if (eventOpt.isPresent()) {
            var event = eventOpt.get();
            if (Boolean.TRUE.equals(event.success())) {
                loanService.processDisbursementResult(event);
            } else {
                loanService.rejectTransaction(event);
            }
        }

    }

    private Optional<DisbursementResultEvent> obtainEvent(String loanIdKey, String payload) {

        var event = objectMapper.readValue(payload, DisbursementResultEvent.class);
        var violations = validator.validate(event);
        if (!violations.isEmpty()) {
            var failureReason = violations.stream()
                    .map(violation -> violation.getPropertyPath() + ": " + violation.getMessage())
                    .sorted()
                    .collect(Collectors.joining("; "));
            log.warn("Rejecting disbursement result for loan key {}: {}", loanIdKey, failureReason);
            throw new ValidationException(event, violations);
        }
        return Optional.of(event);

    }
}
