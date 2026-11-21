package id.ac.ui.cs.apap.simbg5.config;

import java.time.Clock;
import java.time.ZoneId;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * SIMBG timestamps are expressed in Western Indonesia Time (+07:00).
 * Inject {@link Clock} instead of calling {@code now()} directly so time is testable.
 */
@Configuration(proxyBeanMethods = false)
public class TimeConfig {

    public static final ZoneId ZONE = ZoneId.of("Asia/Jakarta");

    @Bean
    public Clock clock() {
        return Clock.system(ZONE);
    }
}
