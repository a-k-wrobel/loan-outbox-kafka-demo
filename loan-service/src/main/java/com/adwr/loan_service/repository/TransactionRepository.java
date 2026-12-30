package com.adwr.loan_service.repository;

import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;

import com.adwr.loan_service.domain.Transaction;

import jakarta.persistence.LockModeType;

public interface TransactionRepository extends JpaRepository<Transaction, Long> {

    @Lock(value = LockModeType.PESSIMISTIC_WRITE)
    public Optional<Transaction> findByTransactionId(String transactionId);

}
