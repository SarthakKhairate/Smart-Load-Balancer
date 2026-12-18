package com.lb.security;
import com.lb.config.SecurityProperties;
import java.nio.charset.StandardCharsets;
import java.security.*;
import java.util.Base64;
import org.slf4j.*;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;

/** The single admin account. Only a BCrypt hash is kept in memory. */
@Component
public class AdminCredentials {
  private static final Logger log = LoggerFactory.getLogger(AdminCredentials.class);
  private final String username, hash; private final PasswordEncoder encoder;

  public AdminCredentials(SecurityProperties p, PasswordEncoder encoder){
    this.encoder = encoder; this.username = p.adminUsername();
    String pw = p.adminPassword();
    if (pw.isBlank()) {
      byte[] b = new byte[18]; new SecureRandom().nextBytes(b);
      pw = Base64.getUrlEncoder().withoutPadding().encodeToString(b);
      log.warn("No lb.security.admin-password set. Generated admin login for THIS RUN -> user: {}  password: {}", username, pw);
    }
    this.hash = encoder.encode(pw);
  }
  public boolean matches(String user, String password){
    boolean u = MessageDigest.isEqual(username.getBytes(StandardCharsets.UTF_8), user.getBytes(StandardCharsets.UTF_8));
    boolean p = encoder.matches(password, hash);          // always evaluated: no early exit on wrong username
    return u && p;
  }
  public String username(){ return username; }
}
