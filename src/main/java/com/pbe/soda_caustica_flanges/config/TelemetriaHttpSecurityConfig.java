package com.pbe.soda_caustica_flanges.config;

import com.pbe.soda_caustica_flanges.controller.TelemetriaHttpController;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.servlet.util.matcher.PathPatternRequestMatcher;

@Configuration
@ConditionalOnProperty(name = "app.telemetria.http.enabled", havingValue = "true")
public class TelemetriaHttpSecurityConfig {
    @Bean
    @Order(1)
    SecurityFilterChain telemetriaHttpFilterChain(HttpSecurity http) throws Exception {
        // Só o POST exato de máquina para máquina usa token de hardware.
        // O restante do site mantém a autenticação e o CSRF originais.
        return http.securityMatcher(PathPatternRequestMatcher.withDefaults()
                        .matcher(HttpMethod.POST, TelemetriaHttpController.ROTA))
                .csrf(AbstractHttpConfigurer::disable)
                .sessionManagement(s -> s.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .authorizeHttpRequests(a -> a.anyRequest().permitAll())
                .build();
    }
}
