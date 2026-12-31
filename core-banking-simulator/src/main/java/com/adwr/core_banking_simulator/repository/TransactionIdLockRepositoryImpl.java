package com.adwr.core_banking_simulator.repository;

import java.sql.PreparedStatement;

import org.springframework.jdbc.core.ConnectionCallback;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
public class TransactionIdLockRepositoryImpl implements TransactionIdLockRepository {

    private final JdbcTemplate jdbcTemplate;

    public TransactionIdLockRepositoryImpl(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    @Override
    public void lockIdempotencyKey(String transactionId) {
        jdbcTemplate.execute((ConnectionCallback<Void>) connection -> {
            try (PreparedStatement statement = connection.prepareStatement(
                    "SELECT pg_advisory_xact_lock(hashtextextended(?, 0))")) {
                statement.setString(1, transactionId);
                statement.execute();
            }
            return null;
        });
    }
}
