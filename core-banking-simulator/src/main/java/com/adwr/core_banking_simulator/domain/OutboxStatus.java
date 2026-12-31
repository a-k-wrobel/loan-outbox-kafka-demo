package com.adwr.core_banking_simulator.domain;

public enum OutboxStatus {
    NEW,
    PROCESSING,
    SENT,
    FAILED
}
