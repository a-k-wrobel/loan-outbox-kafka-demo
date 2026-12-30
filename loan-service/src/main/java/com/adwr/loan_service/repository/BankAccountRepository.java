package com.adwr.loan_service.repository;

import org.springframework.data.jpa.repository.JpaRepository;

import com.adwr.loan_service.domain.BankAccount;

public interface BankAccountRepository extends JpaRepository<BankAccount, Long> {

}
