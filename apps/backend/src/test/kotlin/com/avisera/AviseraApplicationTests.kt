package com.avisera

import org.junit.jupiter.api.Test
import org.springframework.boot.test.context.SpringBootTest
import org.springframework.context.annotation.Import

@Import(TestcontainersConfiguration::class)
@SpringBootTest(properties = ["avisera.password=test-password"])
class AviseraApplicationTests {

	@Test
	fun contextLoads() {
	}

}
