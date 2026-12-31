package com.adwr.loan_service;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;

import com.adwr.loan_service.dto.Disburse;
import com.adwr.loan_service.dto.DisburseRequest;
import com.adwr.loan_service.service.LoanService;

@RestController
@RequestMapping("/api/loans")
public class LoanController {

    private static final Logger log = LoggerFactory.getLogger(LoanController.class);

    private final LoanService loanService;

    public LoanController(LoanService loanService) {
        this.loanService = loanService;
    }

    @PostMapping("/{loanId}/disburse")
    public ResponseEntity<Void> disburse(
            @NotBlank @RequestHeader("Idempotency-Key") String transactionId,
            @PathVariable("loanId") Long loanId,
            @Valid @RequestBody DisburseRequest disburse) {
        log.info("Received disbursement request: transactionId={}, loanId={}, accountId={}, amount={}",
                transactionId, loanId, disburse.accountId(), disburse.withdrawAmount());
        loanService.disburse(new Disburse(loanId, transactionId, disburse.accountId(), disburse.withdrawAmount()));
        log.info("Disbursement request accepted: transactionId={}, loanId={}", transactionId, loanId);
        return ResponseEntity.accepted().build();
    }

}
