package com.adwr.core_banking_simulator;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;

import com.adwr.core_banking_simulator.domain.OutboxEvent;
import com.adwr.core_banking_simulator.repository.OutboxEventRepository;

@SpringBootTest
class CoreBankingSimulatorApplicationTests {

	@Autowired
	private OutboxEventRepository outboxEventRepository;

	@Autowired
	private JdbcTemplate jdbcTemplate;

	@Test
	void contextLoads() {
	}

	@Test
	@Transactional
	void outboxEventsAreStoredInCoreSchema() {
		var event = outboxEventRepository.saveAndFlush(new OutboxEvent(1L, "{}"));

		var coreSchemaCount = jdbcTemplate.queryForObject(
				"SELECT count(*) FROM core_schema.outbox_events WHERE id = ?", Long.class, event.getId());
		var loanSchemaCount = jdbcTemplate.queryForObject(
				"SELECT count(*) FROM loan_schema.outbox_events WHERE id = ?", Long.class, event.getId());

		assertEquals(1L, coreSchemaCount);
		assertEquals(0L, loanSchemaCount);
	}

}
