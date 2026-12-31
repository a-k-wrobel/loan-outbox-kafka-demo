package com.adwr.core_banking_simulator;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.persistence.autoconfigure.EntityScan;

import com.adwr.domain.AccountTransfer;

@SpringBootApplication
@EntityScan(basePackageClasses = AccountTransfer.class)
public class CoreBankingSimulatorApplication {

    public static void main(String[] args) {
        SpringApplication.run(CoreBankingSimulatorApplication.class, args);
    }

}
