package id.ac.ui.cs.apap.simbg5.support;

import id.ac.ui.cs.apap.simbg5.config.CorsProperties;
import id.ac.ui.cs.apap.simbg5.config.JwtConfig;
import id.ac.ui.cs.apap.simbg5.config.SecurityConfig;
import id.ac.ui.cs.apap.simbg5.config.WebConfig;
import id.ac.ui.cs.apap.simbg5.security.BaseResponseWriter;
import id.ac.ui.cs.apap.simbg5.security.SecurityProperties;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.ActiveProfiles;

/**
 * MVC slice with the real security configuration and {@link TestController}. No database.
 */
@Target(ElementType.TYPE)
@Retention(RetentionPolicy.RUNTIME)
@WebMvcTest(controllers = TestController.class)
@Import({SecurityConfig.class, JwtConfig.class, WebConfig.class, BaseResponseWriter.class})
@EnableConfigurationProperties({SecurityProperties.class, CorsProperties.class})
@ActiveProfiles("test")
public @interface WebMvcSliceTest {
}
