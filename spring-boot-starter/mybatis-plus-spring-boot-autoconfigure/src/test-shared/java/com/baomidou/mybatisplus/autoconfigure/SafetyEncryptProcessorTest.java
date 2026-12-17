package com.baomidou.mybatisplus.autoconfigure;

import com.baomidou.mybatisplus.core.toolkit.AES;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.boot.context.properties.source.ConfigurationPropertySources;
import org.springframework.boot.env.OriginTrackedMapPropertySource;
import org.springframework.core.env.MapPropertySource;
import org.springframework.core.env.MutablePropertySources;
import org.springframework.core.env.SimpleCommandLinePropertySource;
import org.springframework.core.env.SystemEnvironmentPropertySource;
import org.springframework.mock.env.MockEnvironment;

import java.util.Collections;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.core.env.StandardEnvironment.SYSTEM_ENVIRONMENT_PROPERTY_SOURCE_NAME;
import static org.springframework.core.env.StandardEnvironment.SYSTEM_PROPERTIES_PROPERTY_SOURCE_NAME;

@Tag("unit")
class SafetyEncryptProcessorTest {

    private static final String KEY = "0123456789abcdef";
    private static final String PASSWORD = "spring.datasource.password";

    private final MockEnvironment environment = new MockEnvironment().withProperty("mpw.key", KEY);
    private final MutablePropertySources sources = environment.getPropertySources();

    @ParameterizedTest
    @ValueSource(booleans = {false, true})
    void profileOverridesDefaultConfig(boolean attached) {
        addConfig("application-prod.yml", Map.of(PASSWORD, encrypted("prod"), "app.user", "admin", "app.token", ""));
        String fallback = encrypted("default");
        addConfig("application.yml", Map.of(PASSWORD, fallback, "app.user", fallback, "app.token", fallback));

        process(attached);

        assertThat(environment.getProperty(PASSWORD)).isEqualTo("prod");
        assertThat(environment.getProperty("app.user")).isEqualTo("admin");
        assertThat(environment.getProperty("app.token")).isEmpty();
    }

    @ParameterizedTest
    @ValueSource(booleans = {false, true})
    void explicitNullPreventsDecryptingDefault(boolean attached) {
        addConfig("application-prod.yml", Collections.singletonMap(PASSWORD, null));
        addConfig("application.yml", Map.of(PASSWORD, encrypted("default")));

        process(attached);

        assertThat(sources.contains("custom-encrypt")).isFalse();
    }

    @Test
    void attachedSourceDecryptsRelaxedOverrideAboveExplicitNull() {
        sources.addLast(new SimpleCommandLinePropertySource("--app.apiKey=" + encrypted("cli-secret")));
        addConfig("application-prod.yml", Collections.singletonMap("app.api-key", null));
        addConfig("application.yml", Map.of("app.api-key", encrypted("default")));

        process(true);

        assertThat(environment.getProperty("app.api-key")).isEqualTo("cli-secret");
    }

    @ParameterizedTest
    @ValueSource(booleans = {false, true})
    void externalPropertiesOverrideEncryptedDefaults(boolean attached) {
        sources.addLast(
                new SimpleCommandLinePropertySource("--app.token=cli", "--app.secret=" + encrypted("cli-secret"),
                        "--app.apiKey=relaxed-cli"));
        sources.addLast(new MapPropertySource(SYSTEM_PROPERTIES_PROPERTY_SOURCE_NAME, Map.of("app.user", "system")));
        sources.addLast(
                new SystemEnvironmentPropertySource(SYSTEM_ENVIRONMENT_PROPERTY_SOURCE_NAME,
                        Map.of("SPRING_DATASOURCE_PASSWORD", "env")));
        String fallback = encrypted("default");
        addConfig(
                "application.yml",
                Map.of(
                        PASSWORD, fallback, "app.token", fallback, "app.user", fallback, "app.secret", fallback,
                        "app.api-key", fallback));

        process(attached);

        assertThat(environment.getProperty(PASSWORD)).isEqualTo("env");
        assertThat(environment.getProperty("app.token")).isEqualTo("cli");
        assertThat(environment.getProperty("app.user")).isEqualTo("system");
        assertThat(environment.getProperty("app.secret")).isEqualTo("cli-secret");
        assertThat(environment.getProperty("app.api-key")).isEqualTo(attached ? "relaxed-cli" : "default");
    }

    @ParameterizedTest
    @ValueSource(booleans = {false, true})
    void decryptsEnvironmentVariableReferencedByPlaceholder(boolean attached) {
        sources.addLast(
                new SystemEnvironmentPropertySource(SYSTEM_ENVIRONMENT_PROPERTY_SOURCE_NAME,
                        Map.of("ENV_SECRET", encrypted("env-secret"))));
        addConfig("application-prod.yml", Map.of(PASSWORD, "${ENV_SECRET}"));

        process(attached);

        assertThat(environment.getProperty(PASSWORD)).isEqualTo("env-secret");
    }

    @ParameterizedTest
    @ValueSource(booleans = {false, true})
    void preservesUnresolvedPlaceholderWhileDecryptingOtherProperties(boolean attached) {
        addConfig("application.yml", Map.of("app.template", "${MISSING}", PASSWORD, encrypted("secret")));

        process(attached);

        assertThat(environment.resolvePlaceholders("${app.template}")).isEqualTo("${MISSING}");
        assertThat(environment.getProperty(PASSWORD)).isEqualTo("secret");
    }

    private void addConfig(String name, Map<String, ?> values) {
        sources.addLast(new OriginTrackedMapPropertySource(name, values));
    }

    private void process(boolean attached) {
        if (attached) {
            ConfigurationPropertySources.attach(environment);
        }
        new SafetyEncryptProcessor().postProcessEnvironment(environment, null);
    }

    private static String encrypted(String value) {
        return "mpw:" + AES.encrypt(value, KEY);
    }
}
