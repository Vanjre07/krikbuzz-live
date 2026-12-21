package com.krikbuzz.security;

import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import java.time.Instant;
import java.util.*;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationRunner;
import org.springframework.context.annotation.Bean;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.oauth2.jwt.*;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

@RestController
@RequestMapping("/api/auth")
public class AuthController {

  private final UserRepository users;
  private final BCryptPasswordEncoder passwords;
  private final JwtEncoder encoder;
  private final long expiration;

  public AuthController(
    UserRepository users,
    BCryptPasswordEncoder passwords,
    JwtEncoder encoder,
    @Value("${JWT_EXPIRATION_MS:86400000}") long expiration
  ) {
    this.users = users;
    this.passwords = passwords;
    this.encoder = encoder;
    this.expiration = expiration;
  }

  record Signup(
    @NotBlank @Email @Size(max = 254) String email,
    @NotBlank @Size(min = 8, max = 72) String password,
    @NotBlank @Size(max = 50) String name
  ) {}

  record Login(
    @NotBlank @Email String email,
    @NotBlank @Size(max = 72) String password
  ) {}

  @PostMapping("/signup")
  Object signup(@Valid @RequestBody Signup data) {
    return token(
      users.save(
        new User(
          normalize(data.email()),
          data.name().trim(),
          passwords.encode(data.password()),
          "FAN"
        )
      )
    );
  }

  @PostMapping("/login")
  Object login(@Valid @RequestBody Login data) {
    var user = users
      .findByEmail(normalize(data.email()))
      .filter(u -> passwords.matches(data.password(), u.password))
      .orElseThrow(() ->
        new ResponseStatusException(
          HttpStatus.UNAUTHORIZED,
          "Invalid credentials"
        )
      );
    return token(user);
  }

  @GetMapping("/me")
  Object me(@AuthenticationPrincipal Jwt jwt) {
    return view(users.findById(Long.parseLong(jwt.getSubject())).orElseThrow());
  }

  private String normalize(String email) {
    return email.trim().toLowerCase(Locale.ROOT);
  }

  private Object token(User u) {
    var now = Instant.now();
    var claims = JwtClaimsSet.builder()
      .subject(u.id.toString())
      .issuedAt(now)
      .expiresAt(now.plusMillis(expiration))
      .claim("role", u.role)
      .build();
    return Map.of(
      "token",
      encoder
        .encode(
          JwtEncoderParameters.from(
            JwsHeader.with(
              org.springframework.security.oauth2.jose.jws.MacAlgorithm.HS256
            ).build(),
            claims
          )
        )
        .getTokenValue(),
      "user",
      view(u)
    );
  }

  private Map<String, Object> view(User u) {
    return Map.of("id", u.id, "name", u.name, "email", u.email, "role", u.role);
  }

  @Bean
  ApplicationRunner admin(
    @Value("${ADMIN_EMAIL:}") String email,
    @Value("${ADMIN_PASSWORD:}") String password
  ) {
    return args -> {
      if (
        !email.isBlank() &&
        !password.isBlank() &&
        users.findByEmail(normalize(email)).isEmpty()
      ) {
        try {
          users.save(
            new User(
              normalize(email),
              "Administrator",
              passwords.encode(password),
              "ADMIN"
            )
          );
        } catch (
          org.springframework.dao.DataIntegrityViolationException ignored
        ) {}
      }
    };
  }
}
