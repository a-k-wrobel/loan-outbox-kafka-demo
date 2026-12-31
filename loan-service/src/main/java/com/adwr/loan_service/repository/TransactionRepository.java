package com.adwr.loan_service.repository;

import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

import com.adwr.loan_service.domain.Transaction;

public interface TransactionRepository extends JpaRepository<Transaction, Long>, TransactionIdLockRepository {

    public Optional<Transaction> findByTransactionId(String transactionId);

}
