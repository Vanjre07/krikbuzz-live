package com.krikbuzz.security;

import com.nimbusds.jose.jwk.source.ImmutableSecret;
import java.nio.charset.StandardCharsets;
import java.util.List;
import javax.crypto.spec.SecretKeySpec;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.*;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.oauth2.jwt.*;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationConverter;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.web.cors.*;

@Configuration
public class SecurityConfig {

  @Bean
  SecretKeySpec signingKey(@Value("${JWT_SECRET}") String secret) {
    if (
      secret.getBytes(StandardCharsets.UTF_8).length < 32
    ) throw new IllegalArgumentException(
      "JWT_SECRET must contain at least 32 bytes"
    );
    return new SecretKeySpec(
      secret.getBytes(StandardCharsets.UTF_8),
      "HmacSHA256"
    );
  }

  @Bean
  JwtEncoder encoder(SecretKeySpec key) {
    return new NimbusJwtEncoder(new ImmutableSecret<>(key));
  }

  @Bean
  JwtDecoder decoder(SecretKeySpec key) {
    return NimbusJwtDecoder.withSecretKey(key).build();
  }

  @Bean
  BCryptPasswordEncoder passwords() {
    return new BCryptPasswordEncoder();
  }

  @Bean
  SecurityFilterChain security(HttpSecurity http) throws Exception {
    var converter = new JwtAuthenticationConverter();
    converter.setJwtGrantedAuthoritiesConverter(jwt ->
      List.of(
        new SimpleGrantedAuthority("ROLE_" + jwt.getClaimAsString("role"))
      )
    );
    return http
      .csrf(c -> c.disable())
      .cors(c -> {})
      .sessionManagement(s ->
        s.sessionCreationPolicy(SessionCreationPolicy.STATELESS)
      )
      .authorizeHttpRequests(a ->
        a
          .requestMatchers("/api/matches/*/simulate")
          .hasRole("ADMIN")
          .requestMatchers(
            org.springframework.http.HttpMethod.POST,
            "/api/matches/*/predictions",
            "/api/matches/*/chat",
            "/api/push/**"
          )
          .authenticated()
          .requestMatchers(
            org.springframework.http.HttpMethod.DELETE,
            "/api/push/**"
          )
          .authenticated()
          .requestMatchers("/api/auth/me", "/api/matches/*/predictions/me")
          .authenticated()
          .anyRequest()
          .permitAll()
      )
      .oauth2ResourceServer(o ->
        o
          .jwt(j -> j.jwtAuthenticationConverter(converter))
          .authenticationEntryPoint((req, res, ex) -> {
            res.setStatus(401);
            res.setContentType("application/json");
            res.getWriter().write("{\"error\":\"Authentication required\"}");
          })
      )
      .exceptionHandling(e ->
        e.accessDeniedHandler((req, res, ex) -> {
          res.setStatus(403);
          res.setContentType("application/json");
          res.getWriter().write("{\"error\":\"Forbidden\"}");
        })
      )
      .build();
  }

  @Bean
  CorsConfigurationSource cors(
    @Value("${FRONTEND_URL:http://localhost:3000}") String origin
  ) {
    var config = new CorsConfiguration();
    config.setAllowedOrigins(List.of(origin.split(",")));
    config.setAllowedMethods(List.of("GET", "POST", "DELETE", "OPTIONS"));
    config.setAllowedHeaders(List.of("*"));
    var source = new UrlBasedCorsConfigurationSource();
    source.registerCorsConfiguration("/**", config);
    return source;
  }
}
