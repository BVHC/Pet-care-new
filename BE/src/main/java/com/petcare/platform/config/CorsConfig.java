package com.petcare.platform.config;

import java.util.List;

import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.CorsConfigurationSource;
import org.springframework.web.cors.UrlBasedCorsConfigurationSource;

/**
 * CORS dùng chung; Spring Security lấy bean này qua {@code http.cors(withDefaults())}.
 * Xác thực bằng bearer token, không dùng cookie nên {@code allowCredentials = false}.
 */
@Configuration
@EnableConfigurationProperties(CorsProperties.class)
public class CorsConfig {

    @Bean
    public CorsConfigurationSource corsConfigurationSource(CorsProperties properties) {
        CorsConfiguration config = new CorsConfiguration();
        config.setAllowedOrigins(properties.allowedOrigins());
        config.setAllowedMethods(List.of("GET", "POST", "PUT", "PATCH", "DELETE", "OPTIONS"));
        config.setAllowedHeaders(List.of("Authorization", "Content-Type", TraceContext.HEADER));
        // Retry-After của 429 (docs/adr/0100): không expose thì JS cross-origin không đọc được số giây phải chờ.
        // X-Total-Count của GET /api/visits khi phân trang (docs/adr/0180).
        config.setExposedHeaders(List.of(TraceContext.HEADER, "Retry-After", "X-Total-Count"));
        config.setAllowCredentials(false);
        config.setMaxAge(3600L);

        UrlBasedCorsConfigurationSource source = new UrlBasedCorsConfigurationSource();
        source.registerCorsConfiguration("/**", config);
        return source;
    }
}
