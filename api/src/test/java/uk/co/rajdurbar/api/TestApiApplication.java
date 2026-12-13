package uk.co.rajdurbar.api;

import org.springframework.boot.SpringApplication;

public class TestApiApplication {

	public static void main(String[] args) {
		// 'local' lets the app run without the CloudFront secret (see OriginVerifyFilter).
		SpringApplication.from(ApiApplication::main).with(TestcontainersConfiguration.class)
				.withAdditionalProfiles("local").run(args);
	}

}
