package com.adwr.loan_service.repository;

import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.adwr.loan_service.domain.Transaction;

import jakarta.persistence.LockModeType;

public interface TransactionRepository extends JpaRepository<Transaction, Long>, TransactionIdLockRepository {

    public Optional<Transaction> findByTransactionId(String transactionId);

    @Lock(value = LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT t FROM Transaction t WHERE t.transactionId = :transactionId")
    public Optional<Transaction> findByTransactionIdWithLock(@Param("transactionId") String transactionId);

}
