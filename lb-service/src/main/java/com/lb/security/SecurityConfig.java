package com.lb.security;
import com.lb.config.SecurityProperties;
import com.nimbusds.jose.jwk.source.ImmutableSecret;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.security.SecureRandom;
import javax.crypto.SecretKey;
import javax.crypto.spec.SecretKeySpec;
import org.slf4j.*;
import org.springframework.context.annotation.*;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.*;
import org.springframework.security.web.SecurityFilterChain;

/**
 * Stateless JWT security (HS256).
 *  public : /lb/** (proxied traffic), login, backend heartbeat (guarded by its own token), health, /error
 *  admin  : everything else under /api/** and /actuator/**
 */
@Configuration @EnableWebSecurity
public class SecurityConfig {
  private static final Logger log = LoggerFactory.getLogger(SecurityConfig.class);

  @Bean SecretKey jwtKey(SecurityProperties p){
    byte[] k;
    if (p.jwtSecret().isBlank()) {
      k = new byte[32]; new SecureRandom().nextBytes(k);
      log.warn("lb.security.jwt-secret not set: using a random key; all tokens become invalid on restart");
    } else {
      k = p.jwtSecret().getBytes(StandardCharsets.UTF_8);
      if (k.length < 32) throw new IllegalStateException("lb.security.jwt-secret must be at least 32 bytes");
    }
    return new SecretKeySpec(k, "HmacSHA256");
  }
  @Bean JwtDecoder jwtDecoder(SecretKey key){ return NimbusJwtDecoder.withSecretKey(key).macAlgorithm(MacAlgorithm.HS256).build(); }
  @Bean JwtEncoder jwtEncoder(SecretKey key){ return new NimbusJwtEncoder(new ImmutableSecret<>(key)); }
  @Bean PasswordEncoder passwordEncoder(){ return new BCryptPasswordEncoder(); }

  @Bean SecurityFilterChain chain(HttpSecurity http, SecurityProperties props) throws Exception {
    List<String> open = new ArrayList<>(List.of("/lb/**", "/api/auth/login", "/api/registry/heartbeat", "/actuator/health", "/actuator/health/**", "/actuator/info", "/error"));
    if (props.publicMetrics()) open.add("/actuator/prometheus");   // metrics only; restrict at network level in production
    http.csrf(c -> c.disable())                                   // no cookies/sessions: bearer tokens only
        .cors(Customizer.withDefaults())
        .sessionManagement(s -> s.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
        .authorizeHttpRequests(a -> a
            .requestMatchers(open.toArray(String[]::new)).permitAll()
            .requestMatchers("/api/**", "/actuator/**").hasAuthority("SCOPE_admin")
            .anyRequest().denyAll())
        .oauth2ResourceServer(o -> o.jwt(Customizer.withDefaults()));
    return http.build();
  }
}
