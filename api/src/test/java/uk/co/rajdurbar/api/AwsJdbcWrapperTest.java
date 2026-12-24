package uk.co.rajdurbar.api;

import static org.assertj.core.api.Assertions.assertThat;

import javax.sql.DataSource;

import com.zaxxer.hikari.HikariDataSource;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIf;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.DockerClientFactory;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;
import org.testcontainers.utility.DockerImageName;

/**
 * The app starts through the AWS Advanced JDBC Wrapper, as it does in AWS
 * (infra/modules/api): Spring picks the wrapper driver from the
 * jdbc:aws-wrapper: URL, and Flyway runs its migrations through it with its
 * own user. The IAM plugin itself needs real RDS, so it is switched off here
 * (wrapperPlugins empty); everything else is the production path.
 */
@SpringBootTest(properties = {
        "app.origin-verify-secret=test-secret",
        "app.email.poll-interval=1h",
        "app.staff.password-hash=$argon2id$v=19$m=19456,t=2,p=1$4xvObkP2Rq+8sDCpNSD+4A$aYzcAT54CCrLv9XVmF/m501GZXO2EdDSjYSyHzMRAUU",
        // No calls to Have I Been Pwned from tests.
        "app.staff.pwned-check=false",
})
@Testcontainers
@EnabledIf("dockerAvailable")
class AwsJdbcWrapperTest {

    static boolean dockerAvailable() {
        return DockerClientFactory.instance().isDockerAvailable();
    }

    @Container
    static final PostgreSQLContainer postgres = new PostgreSQLContainer(DockerImageName.parse("postgres:17-alpine"));

    @DynamicPropertySource
    static void wrapperUrl(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", () -> {
            String url = postgres.getJdbcUrl().replace("jdbc:postgresql:", "jdbc:aws-wrapper:postgresql:");
            return url + (url.contains("?") ? "&" : "?") + "wrapperPlugins=";
        });
        registry.add("spring.datasource.username", postgres::getUsername);
        registry.add("spring.datasource.password", postgres::getPassword);
        // As in AWS, Flyway gets its own user, so it builds its own connection from the URL.
        registry.add("spring.flyway.user", postgres::getUsername);
        registry.add("spring.flyway.password", postgres::getPassword);
    }

    @Autowired
    DataSource dataSource;

    @Autowired
    JdbcClient jdbc;

    @Test
    void connectsThroughTheWrapperAndRunsMigrations() {
        assertThat(((HikariDataSource) dataSource).getDriverClassName()).isEqualTo("software.amazon.jdbc.Driver");

        Integer applied = jdbc.sql("select count(*) from flyway_schema_history where success").query(Integer.class).single();
        assertThat(applied).isPositive();
    }
}
