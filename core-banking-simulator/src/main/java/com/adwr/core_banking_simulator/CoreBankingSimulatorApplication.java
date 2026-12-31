package com.adwr.core_banking_simulator;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.persistence.autoconfigure.EntityScan;
import org.springframework.scheduling.annotation.EnableScheduling;

import com.adwr.core_banking_simulator.domain.AccountTransfer;

@SpringBootApplication
@EntityScan(basePackageClasses = AccountTransfer.class)
@EnableScheduling
public class CoreBankingSimulatorApplication {

    public static void main(String[] args) {
        SpringApplication.run(CoreBankingSimulatorApplication.class, args);
    }

}
