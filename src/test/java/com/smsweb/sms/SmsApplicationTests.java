package com.smsweb.sms;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.boot.test.context.SpringBootTest;

/**
 * Starts the whole application (Flyway migrations, Hibernate schema validation, every bean) against the
 * database configured for this machine. `./gradlew test` passes the values of the git-ignored
 * local.env.properties (see build.gradle.kts); without a database password configured the test is skipped,
 * so a build machine without a database still builds.
 *
 * Note: like bootRun, this applies pending Flyway migrations to that local database.
 */
@SpringBootTest
@EnabledIfEnvironmentVariable(named = "SPRING_DATASOURCE_PASSWORD", matches = ".+",
        disabledReason = "No database configured (local.env.properties or SPRING_DATASOURCE_PASSWORD)")
class SmsApplicationTests {

    @Test
    void contextLoads() {
    }

}
