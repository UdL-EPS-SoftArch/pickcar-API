package cat.udl.eps.softarch.demo.config;

import java.util.Arrays;
import java.util.List;

import cat.udl.eps.softarch.demo.domain.User;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.security.access.hierarchicalroles.RoleHierarchy;
import org.springframework.security.access.hierarchicalroles.RoleHierarchyImpl;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.data.repository.query.SecurityEvaluationContextExtension;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.access.AccessDeniedHandlerImpl;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.CorsConfigurationSource;
import org.springframework.web.cors.UrlBasedCorsConfigurationSource;

@Configuration
@EnableWebSecurity
@EnableMethodSecurity
public class WebSecurityConfig {
    @Value("${allowed-origins}")
    String[] allowedOrigins;

    @Bean
    protected SecurityFilterChain securityFilterChain(HttpSecurity http, JwtUserConverter jwtUserConverter) throws Exception {
        http.authorizeHttpRequests((auth) -> auth
                .requestMatchers("/profile/**", "/explorer/**").denyAll()
                .requestMatchers(HttpMethod.POST, "/login").permitAll()     // Issues the JWT access tokens
                .requestMatchers(HttpMethod.GET, "/identity").authenticated()
                .requestMatchers(HttpMethod.GET, "/users").authenticated()
                .requestMatchers(HttpMethod.POST, "/users").anonymous()
                .requestMatchers(HttpMethod.POST, "/users/*").denyAll()
                .requestMatchers(HttpMethod.GET, "/records").permitAll()    // Allow listing public records
                .requestMatchers(HttpMethod.GET, "/records/*").permitAll()  // Allow retrieving public records
                .requestMatchers(HttpMethod.GET, "/documents").authenticated()
                .requestMatchers(HttpMethod.POST, "/documents").authenticated()
                .requestMatchers("/auditLogs", "/auditLogs/**").hasRole("ADMIN")
                // Payment provider webhooks: no login, authenticated by the provider's signature
                .requestMatchers(HttpMethod.POST, "/webhooks/stripe").permitAll()
                .requestMatchers(HttpMethod.GET, "/*/*").authenticated()
                .requestMatchers(HttpMethod.POST, "/*/*").authenticated()
                .requestMatchers(HttpMethod.PUT, "/*/*").authenticated()
                .requestMatchers(HttpMethod.PATCH, "/*/*").authenticated()
                .requestMatchers(HttpMethod.DELETE, "/*/*").authenticated()
                // Association endpoints (e.g. /records/{id}/ownedBy) are read-only
                .requestMatchers(HttpMethod.GET, "/*/*/**").authenticated()
                .requestMatchers("/*/*/**").denyAll()
                .anyRequest().authenticated())
            .csrf((csrf) -> csrf.disable())
            .sessionManagement((session) -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
            .cors((cors) -> cors.configurationSource(corsConfigurationSource()))
            .httpBasic((httpBasic) -> httpBasic.realmName("demo"))
            .oauth2ResourceServer((oauth2) -> oauth2
                .jwt((jwt) -> jwt.jwtAuthenticationConverter(jwtUserConverter)))
            // Keep the standard 403 response: otherwise the resource server replaces it for every request
            .exceptionHandling((exceptions) -> exceptions.accessDeniedHandler(new AccessDeniedHandlerImpl()));
        return http.build();
    }

    @Bean
    CorsConfigurationSource corsConfigurationSource() {
        CorsConfiguration corsConfiguration = new CorsConfiguration();
        corsConfiguration.setAllowedOriginPatterns(Arrays.asList(allowedOrigins));
        corsConfiguration.setAllowedMethods(Arrays.asList("GET", "POST", "PUT", "PATCH", "DELETE", "OPTIONS"));
        corsConfiguration.setAllowedHeaders(List.of("*"));
        corsConfiguration.setAllowCredentials(true);
        UrlBasedCorsConfigurationSource source = new UrlBasedCorsConfigurationSource();
        source.registerCorsConfiguration("/**", corsConfiguration);
        return source;
    }

    @Bean
    public SecurityEvaluationContextExtension securityEvaluationContextExtension(RoleHierarchy roleHierarchy) {
        SecurityEvaluationContextExtension extension = new SecurityEvaluationContextExtension();
        extension.setRoleHierarchy(roleHierarchy);
        return extension;
    }

    /**
     * ADMIN > COMPANY_STAFF > DRIVER (#171). Spring Security applies it to the request matchers
     * and to @PreAuthorize; the SpEL of the repository queries gets it from the extension above.
     */
    @Bean
    static RoleHierarchy roleHierarchy() {
        return RoleHierarchyImpl.withDefaultRolePrefix()
                .role(User.Role.ADMIN.name()).implies(User.Role.COMPANY_STAFF.name())
                .role(User.Role.COMPANY_STAFF.name()).implies(User.Role.DRIVER.name())
                .build();
    }
}
