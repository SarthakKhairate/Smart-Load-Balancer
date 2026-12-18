package com.lb.admin;
import com.lb.config.LbProperties;
import com.lb.pool.PoolManager;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

/** Self-registration: backends POST a heartbeat every few seconds; they disappear from the pool when heartbeats stop. */
@RestController @RequestMapping("/api/registry")
public class RegistryController {
  public record Heartbeat(@NotBlank @Size(max = 512) String url, @Min(1) @Max(100) Integer weight) {}
  private final PoolManager pool; private final UrlValidator validator; private final LbProperties props;
  public RegistryController(PoolManager p, UrlValidator v, LbProperties pr){ pool = p; validator = v; props = pr; }

  @PostMapping("/heartbeat") @ResponseStatus(HttpStatus.NO_CONTENT)
  public void heartbeat(@Valid @RequestBody Heartbeat hb, @RequestHeader(value = "X-Registry-Token", required = false) String token){
    String expected = props.registry().token();
    if (!expected.isEmpty() && !MessageDigest.isEqual(expected.getBytes(StandardCharsets.UTF_8), (token == null ? "" : token).getBytes(StandardCharsets.UTF_8)))
      throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Bad registry token");
    pool.heartbeat(validator.normalize(hb.url()), hb.weight() == null ? 1 : hb.weight());
  }
}
