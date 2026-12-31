package com.adwr.loan_service.repository;

public interface TransactionIdLockRepository {

    void lockIdempotencyKey(String transactionId);
}
