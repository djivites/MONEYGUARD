package com.moneyguard;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.ActiveProfiles;

import com.moneyguard.testsupport.TestChannelConfiguration;

/**
 * Full Spring context on an embedded PostgreSQL, with the "test" profile. Outgoing chat
 * messages go to a {@link com.moneyguard.testsupport.RecordingChannel}.
 */
@Target(ElementType.TYPE)
@Retention(RetentionPolicy.RUNTIME)
@SpringBootTest
@Import({ EmbeddedPostgresConfiguration.class, TestChannelConfiguration.class })
@ActiveProfiles("test")
public @interface IntegrationTest {
}
