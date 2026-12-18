plugins {
	java
	id("org.springframework.boot") version "4.2.0"
	id("io.spring.dependency-management") version "1.1.7"
}

group = "com.northgate"
version = "0.0.1-SNAPSHOT"

java {
	toolchain {
		languageVersion = JavaLanguageVersion.of(21)
	}
}

repositories {
	mavenCentral()
}

extra["springModulithVersion"] = "2.2.0-M1"

dependencies {
	implementation("org.springframework.boot:spring-boot-starter-actuator")
	implementation("org.springframework.boot:spring-boot-starter-validation")
	implementation("org.springframework.boot:spring-boot-starter-security")
	implementation("org.springframework.boot:spring-boot-starter-webmvc")
	implementation("org.springframework.modulith:spring-modulith-observability-api")
	implementation("org.springframework.modulith:spring-modulith-starter-core")
	implementation("org.springframework.boot:spring-boot-starter-oauth2-resource-server")
	implementation("org.springframework.boot:spring-boot-starter-rabbitmq")
	// Phase 6.24: Swagger UI and OpenAPI 3 (springdoc 3.3.x is built on Spring Boot 4.2.0)
	implementation("org.springdoc:springdoc-openapi-starter-webmvc-ui:3.3.0")
	// Persistence
    implementation("org.springframework.boot:spring-boot-starter-data-jpa")
    runtimeOnly("org.postgresql:postgresql")
    // Database migrations
    implementation("org.springframework.boot:spring-boot-starter-flyway")
    runtimeOnly("org.flywaydb:flyway-database-postgresql")
    // Password security
    implementation("org.springframework.security:spring-security-crypto" )
	implementation("org.springframework.boot:spring-boot-starter-actuator")
	implementation("org.bouncycastle:bcprov-jdk18on:1.83")
	runtimeOnly("org.springframework.modulith:spring-modulith-actuator")
	runtimeOnly("org.springframework.modulith:spring-modulith-observability-core")
	// Observability: traceId/spanId in every log line (W3C traceparent over HTTP and RabbitMQ)
	// and Prometheus metrics at /actuator/prometheus. See docs/OBSERVABILITY.md.
	implementation("org.springframework.boot:spring-boot-micrometer-tracing-opentelemetry")
	implementation("io.micrometer:micrometer-tracing-bridge-otel") // puts traceId/spanId in the MDC
	runtimeOnly("io.micrometer:micrometer-registry-prometheus")
	testImplementation("org.springframework.boot:spring-boot-starter-actuator-test")
	testImplementation("org.springframework.boot:spring-boot-starter-validation-test")
	testImplementation("org.springframework.boot:spring-boot-starter-webmvc-test")
	testImplementation("org.springframework.modulith:spring-modulith-starter-test")
	testImplementation("com.tngtech.archunit:archunit-junit5:1.4.1")
	// Phase 6.22: isolated PostgreSQL for read model tests (test scope only)
	testImplementation("org.testcontainers:testcontainers-postgresql")
	testImplementation("org.testcontainers:testcontainers-junit-jupiter")
	// Phase 6.25: isolated RabbitMQ broker for publisher and consumer tests
	testImplementation("org.testcontainers:testcontainers-rabbitmq")
	testRuntimeOnly("org.junit.platform:junit-platform-launcher")
}

dependencyManagement {
	imports {
		mavenBom("org.springframework.modulith:spring-modulith-bom:${property("springModulithVersion")}")
	}
}

tasks.withType<Test> {
	useJUnitPlatform()

	// Integration tests use Testcontainers (never the developer's services).
	// On Colima export DOCKER_HOST and TESTCONTAINERS_DOCKER_SOCKET_OVERRIDE
	// (docs/testing.md). A skipped test is a build failure: database and
	// broker tests must never disappear silently. -PallowSkippedTests opts out.
	val allowSkipped = project.hasProperty("allowSkippedTests")
	addTestListener(object : TestListener {
		override fun beforeSuite(suite: TestDescriptor) {}
		override fun beforeTest(testDescriptor: TestDescriptor) {}
		override fun afterTest(testDescriptor: TestDescriptor, result: TestResult) {}
		override fun afterSuite(suite: TestDescriptor, result: TestResult) {
			if (suite.parent == null) {
				logger.lifecycle(
					"Tests: ${result.testCount} run, ${result.successfulTestCount} passed, " +
						"${result.failedTestCount} failed, ${result.skippedTestCount} skipped")
				if (result.skippedTestCount > 0 && !allowSkipped) {
					throw GradleException(
						"${result.skippedTestCount} test(s) were skipped. Is Docker available? " +
							"Use -PallowSkippedTests only for a deliberate partial run.")
				}
			}
		}
	})
}

// Phase 6.24: regenerate docs/api/openapi.{json,yaml} from the running
// application (Testcontainers; Docker required). The test verifies the
// document before writing it.
tasks.register<Test>("exportOpenApi") {
	description = "Exports the verified OpenAPI documents to docs/api"
	group = "documentation"
	testClassesDirs = sourceSets["test"].output.classesDirs
	classpath = sourceSets["test"].runtimeClasspath
	useJUnitPlatform()
	filter { includeTestsMatching("*OpenApiDocumentationTest") }
	systemProperty("northgate.openapi.export-dir", layout.projectDirectory.dir("docs/api").asFile.absolutePath)
	outputs.upToDateWhen { false }
}

// ./gradlew bootRun reads the repository's .env, like npm run dev does.
// Variables already set in the shell win.
tasks.named<org.springframework.boot.gradle.tasks.run.BootRun>("bootRun") {
    val envFile = rootProject.file("../../../.env")
    if (envFile.isFile) {
        envFile.readLines()
            .map { it.trim() }
            .filter { it.isNotEmpty() && !it.startsWith("#") && "=" in it }
            .map { it.substringBefore("=").trim() to it.substringAfter("=").trim().removeSurrounding("\"") }
            .filter { (key, _) -> System.getenv(key) == null }
            .forEach { (key, value) -> environment(key, value) }
    }
}
