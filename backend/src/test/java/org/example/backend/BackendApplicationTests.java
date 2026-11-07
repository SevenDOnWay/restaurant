package org.example.backend;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;

import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

@SpringBootTest
class BackendApplicationTests {

	@Autowired
	private JdbcTemplate jdbcTemplate;

	@Test
	void contextLoads() {
	}

	@Test
	void testNeonDatabaseConnection() {
		String version = jdbcTemplate.queryForObject("SELECT version()", String.class);
		System.out.println("=========================================");
		System.out.println("Neon PostgreSQL Connected Successfully!");
		System.out.println("Version: " + version);
		System.out.println("=========================================");
		assertNotNull(version);
		assertTrue(version.contains("PostgreSQL"));
	}

}
