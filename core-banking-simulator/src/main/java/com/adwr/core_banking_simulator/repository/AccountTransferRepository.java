package com.adwr.core_banking_simulator.repository;

import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.repository.query.Param;

import com.adwr.core_banking_simulator.domain.AccountTransfer;

public interface AccountTransferRepository extends JpaRepository<AccountTransfer, Long>, TransactionIdLockRepository {

    Optional<AccountTransfer> findByTransactionId(@Param("transactionId") String transactionId);
}
