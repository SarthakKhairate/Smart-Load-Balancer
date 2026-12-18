package com.lb.security;
import com.lb.config.SecurityProperties;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import java.time.*;
import org.springframework.http.HttpStatus;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.*;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

@RestController @RequestMapping("/api/auth")
public class AuthController {
  public record LoginRequest(@NotBlank String username, @NotBlank String password) {}
  public record LoginResponse(String token, long expiresInSeconds) {}

  private final AdminCredentials creds; private final JwtEncoder encoder; private final LoginThrottle throttle; private final long ttlSeconds;
  public AuthController(AdminCredentials c, JwtEncoder e, LoginThrottle t, SecurityProperties p){ creds = c; encoder = e; throttle = t; ttlSeconds = p.tokenTtlMinutes() * 60; }

  @PostMapping("/login")
  public LoginResponse login(@Valid @RequestBody LoginRequest req, HttpServletRequest http){
    String ip = http.getRemoteAddr();
    if (throttle.blocked(ip)) throw new ResponseStatusException(HttpStatus.TOO_MANY_REQUESTS, "Too many failed attempts, try again in a minute");
    if (!creds.matches(req.username(), req.password())) { throttle.fail(ip); throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Invalid credentials"); }
    throttle.reset(ip);
    Instant now = Instant.now();
    JwtClaimsSet claims = JwtClaimsSet.builder().issuer("lb-service").subject(creds.username())
        .issuedAt(now).expiresAt(now.plusSeconds(ttlSeconds)).claim("scope", "admin").build();
    String token = encoder.encode(JwtEncoderParameters.from(JwsHeader.with(MacAlgorithm.HS256).build(), claims)).getTokenValue();
    return new LoginResponse(token, ttlSeconds);
  }
}
