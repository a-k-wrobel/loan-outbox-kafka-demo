package com.adwr.domain;

public enum OutboxStatus {
    NEW,
    PROCESSING,
    SENT,
    FAILED
}
