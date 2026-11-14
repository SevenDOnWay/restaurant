package org.example.backend;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;

@SpringBootTest
class BackendApplicationTests {

	static {
		BackendApplication.loadDotenv();
	}

	@Test
	void contextLoads() {
	}
}
