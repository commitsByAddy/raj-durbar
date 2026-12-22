plugins {
	java
	id("org.springframework.boot") version "4.2.0"
	id("io.spring.dependency-management") version "1.1.7"
}

group = "uk.co.rajdurbar"
version = "0.0.1-SNAPSHOT"
description = "Raj Durbar API"

java {
	toolchain {
		languageVersion = JavaLanguageVersion.of(25)
	}
}

repositories {
	mavenCentral()
}

dependencies {
	implementation("org.springframework.boot:spring-boot-starter-actuator")
	implementation("org.springframework.boot:spring-boot-starter-flyway")
	implementation("org.springframework.boot:spring-boot-starter-jdbc")
	implementation("org.springframework.boot:spring-boot-starter-webmvc")
	implementation("org.flywaydb:flyway-database-postgresql")
	// Argon2id for the staff password; Spring's encoder uses Bouncy Castle's implementation.
	implementation("org.springframework.security:spring-security-crypto")
	implementation("org.bouncycastle:bcprov-jdk18on:1.87")
	// Guest booking emails through SES (hld.md 2); credentials come from the ECS task role.
	implementation(platform("software.amazon.awssdk:bom:2.46.7"))
	implementation("software.amazon.awssdk:sesv2")
	runtimeOnly("org.postgresql:postgresql")
	// In AWS the API logs in to RDS with IAM tokens, not a password (hld.md 3.2):
	// DB_URL=jdbc:aws-wrapper:postgresql://...?wrapperPlugins=iam. The IAM plugin
	// needs the SDK's RDS module to sign tokens with the ECS task role.
	runtimeOnly("software.amazon.jdbc:aws-advanced-jdbc-wrapper:4.8.0")
	runtimeOnly("software.amazon.awssdk:rds")
	testImplementation("org.springframework.boot:spring-boot-starter-actuator-test")
	testImplementation("org.springframework.boot:spring-boot-starter-flyway-test")
	testImplementation("org.springframework.boot:spring-boot-starter-jdbc-test")
	testImplementation("org.springframework.boot:spring-boot-starter-webmvc-test")
	testImplementation("org.springframework.boot:spring-boot-testcontainers")
	testImplementation("org.testcontainers:testcontainers-junit-jupiter")
	testImplementation("org.testcontainers:testcontainers-postgresql")
	testRuntimeOnly("org.junit.platform:junit-platform-launcher")
}

tasks.withType<Test> {
	useJUnitPlatform()
	testLogging {
		// Show each test in CI logs, so skipped integration tests are visible.
		events("passed", "skipped", "failed")
		// Full assertion messages in CI logs, so a failure can be fixed without a rerun.
		exceptionFormat = org.gradle.api.tasks.testing.logging.TestExceptionFormat.FULL
	}
}

// Writes the guest emails as HTML and text files with sample data, to look at
// the layout in a browser: build/email-preview/*.html
tasks.register<JavaExec>("previewEmails") {
	group = "application"
	description = "Writes the guest emails to build/email-preview"
	classpath = sourceSets["test"].runtimeClasspath
	mainClass = "uk.co.rajdurbar.api.booking.PreviewBookingEmails"
	args(layout.buildDirectory.dir("email-preview").get().asFile.path)
}

// Prints the Argon2id hash to store as STAFF_PASSWORD_HASH (docs/checklist.md, Phase 8).
tasks.register<JavaExec>("hashStaffPassword") {
	group = "application"
	description = "Hashes a new shared staff password for STAFF_PASSWORD_HASH"
	classpath = sourceSets["main"].runtimeClasspath
	mainClass = "uk.co.rajdurbar.api.staff.HashStaffPassword"
	standardInput = System.`in`
}
