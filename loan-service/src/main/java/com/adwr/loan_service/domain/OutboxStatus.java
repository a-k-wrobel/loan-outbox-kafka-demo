package com.adwr.loan_service.domain;

public enum OutboxStatus {
    NEW,
    PROCESSING,
    SENT,
    FAILED
}
