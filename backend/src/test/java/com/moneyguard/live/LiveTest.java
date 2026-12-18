package com.moneyguard.live;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

import org.junit.jupiter.api.Tag;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.ActiveProfiles;

import com.moneyguard.EmbeddedPostgresConfiguration;

/**
 * A test that calls real external services with the keys in backend/.env.
 * Excluded from normal builds and CI; run with {@code mvnw test -Plive}.
 */
@Target(ElementType.TYPE)
@Retention(RetentionPolicy.RUNTIME)
@Tag("live")
@SpringBootTest
@Import(EmbeddedPostgresConfiguration.class)
@ActiveProfiles("live")
public @interface LiveTest {
}
