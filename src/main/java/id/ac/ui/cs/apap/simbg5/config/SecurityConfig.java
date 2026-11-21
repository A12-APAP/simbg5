package id.ac.ui.cs.apap.simbg5.config;

import id.ac.ui.cs.apap.simbg5.security.ApiKeyAuthenticationFilter;
import id.ac.ui.cs.apap.simbg5.security.BaseResponseWriter;
import id.ac.ui.cs.apap.simbg5.security.JsonAccessDeniedHandler;
import id.ac.ui.cs.apap.simbg5.security.JsonAuthenticationEntryPoint;
import id.ac.ui.cs.apap.simbg5.security.SecurityProperties;
import java.util.ArrayList;
import java.util.List;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.annotation.Order;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationConverter;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.AnonymousAuthenticationFilter;

/**
 * Two stateless filter chains:
 * <ul>
 *   <li>{@code /api/internal/**}: service-to-service calls, authenticated by {@code X-API-KEY}.</li>
 *   <li>everything else: frontend calls, authenticated by an HS256 Bearer JWT from Profile.</li>
 * </ul>
 * Role checks per endpoint use {@code @PreAuthorize("hasAnyRole('ADMIN', ...)")} on controllers.
 */
@Configuration(proxyBeanMethods = false)
@EnableMethodSecurity
public class SecurityConfig {

    public static final String INTERNAL_API = "/api/internal/**";

    /** Reachable without a token. API docs can be switched off with {@code API_DOCS_ENABLED=false}. */
    private static final List<String> PUBLIC_PATHS = List.of(
            "/actuator/health/**", "/actuator/info", "/error",
            "/v3/api-docs/**", "/swagger-ui/**", "/swagger-ui.html");

    @Bean
    @Order(1)
    SecurityFilterChain internalApiFilterChain(
            HttpSecurity http, SecurityProperties properties, BaseResponseWriter writer) throws Exception {
        var entryPoint = new JsonAuthenticationEntryPoint(writer, properties.internalUnauthorizedMessage());
        http.securityMatcher(INTERNAL_API)
                .csrf(AbstractHttpConfigurer::disable)
                .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .addFilterBefore(
                        new ApiKeyAuthenticationFilter(properties.apiKey()), AnonymousAuthenticationFilter.class)
                .authorizeHttpRequests(auth -> auth.anyRequest().hasRole(ApiKeyAuthenticationFilter.ROLE))
                .exceptionHandling(ex -> ex.authenticationEntryPoint(entryPoint));
        return http.build();
    }

    @Bean
    @Order(2)
    SecurityFilterChain publicApiFilterChain(
            HttpSecurity http,
            SecurityProperties properties,
            BaseResponseWriter writer,
            JwtAuthenticationConverter jwtAuthenticationConverter) throws Exception {
        var entryPoint = new JsonAuthenticationEntryPoint(writer, properties.unauthorizedMessage());
        var accessDeniedHandler = new JsonAccessDeniedHandler(writer, properties.forbiddenMessage());
        http.csrf(AbstractHttpConfigurer::disable)
                .cors(Customizer.withDefaults())
                .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .authorizeHttpRequests(auth -> auth
                        .requestMatchers(publicPaths(properties)).permitAll()
                        .anyRequest().authenticated())
                .oauth2ResourceServer(oauth2 -> oauth2
                        .jwt(jwt -> jwt.jwtAuthenticationConverter(jwtAuthenticationConverter))
                        .authenticationEntryPoint(entryPoint)
                        .accessDeniedHandler(accessDeniedHandler))
                .exceptionHandling(ex -> ex
                        .authenticationEntryPoint(entryPoint)
                        .accessDeniedHandler(accessDeniedHandler));
        return http.build();
    }

    private static String[] publicPaths(SecurityProperties properties) {
        List<String> paths = new ArrayList<>(PUBLIC_PATHS);
        paths.addAll(properties.extraPublicPaths());
        return paths.toArray(String[]::new);
    }
}
