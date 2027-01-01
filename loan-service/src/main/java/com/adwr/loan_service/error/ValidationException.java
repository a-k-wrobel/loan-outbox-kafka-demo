package com.adwr.loan_service.error;

import java.util.Set;

import com.adwr.loan_service.event.DisbursementResultEvent;

import jakarta.validation.ConstraintViolation;

public class ValidationException extends RuntimeException {

    private final DisbursementResultEvent event;
    private final Set<ConstraintViolation<DisbursementResultEvent>> violations;

    public ValidationException(DisbursementResultEvent event,
            Set<ConstraintViolation<DisbursementResultEvent>> violations) {
        this.event = event;
        this.violations = violations;
    }

    public DisbursementResultEvent getEvent() {
        return event;
    }

    public Set<ConstraintViolation<DisbursementResultEvent>> getViolations() {
        return violations;
    }

}
