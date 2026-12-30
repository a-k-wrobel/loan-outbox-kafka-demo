package com.adwr.loan_service;

import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.adwr.loan_service.dto.Disburse;
import com.adwr.loan_service.dto.DisburseRequest;
import com.adwr.loan_service.service.LoanService;

@RestController
@RequestMapping("/api/loans/{loanId}")
public class LoanController {

    private final LoanService loanService;

    public LoanController(LoanService loanService) {
        this.loanService = loanService;
    }

    @PostMapping("/disburse")
    public ResponseEntity<Void> disburse(
            @RequestHeader("X-Idempotency-Key") String transactionId, @PathVariable Long loanId, @RequestBody DisburseRequest disburse) {
        loanService.disburse(new Disburse(loanId, transactionId, disburse.accountId(), disburse.withrawAmount()));
        return ResponseEntity.accepted().build();
    }

}
