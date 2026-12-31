package com.adwr.core_banking_simulator.repository;

public interface TransactionIdLockRepository {

    void lockIdempotencyKey(String transactionId);
}
