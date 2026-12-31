package com.adwr.core_banking_simulator.error;

import java.util.Set;

import com.adwr.core_banking_simulator.event.DisbursementRequestedEvent;

import jakarta.validation.ConstraintViolation;

public class ValidationException extends RuntimeException {

    private final DisbursementRequestedEvent event;
    private final Set<ConstraintViolation<DisbursementRequestedEvent>> violations;

    public ValidationException(DisbursementRequestedEvent event,
            Set<ConstraintViolation<DisbursementRequestedEvent>> violations) {
        this.event = event;
        this.violations = violations;
    }

    public DisbursementRequestedEvent getEvent() {
        return event;
    }

    public Set<ConstraintViolation<DisbursementRequestedEvent>> getViolations() {
        return violations;
    }

}
