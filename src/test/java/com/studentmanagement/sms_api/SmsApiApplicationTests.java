package com.studentmanagement.sms_api;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;

@SpringBootTest(properties = {"spring.ai.model.chat=none", "app.ai.enabled=false"})
class SmsApiApplicationTests {

	@Test
	void contextLoads() {
	}

}
