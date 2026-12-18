package com.lb.admin;
import com.lb.pool.*;
import java.io.IOException;
import java.net.URI;
import java.net.http.*;
import java.time.Duration;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

/** Lets the dashboard trigger the sample backend's /chaos endpoint (browser -> LB admin API -> backend), so no CORS and no direct backend access. */
@RestController @RequestMapping("/api/servers")
public class ChaosProxyController {
  private final PoolManager pool;
  private final HttpClient client = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(2)).build();
  public ChaosProxyController(PoolManager pool){ this.pool = pool; }

  @PostMapping(value = "/{id}/chaos", produces = "application/json")
  public String chaos(@PathVariable long id, @RequestParam(defaultValue = "0") long latencyMs,
                      @RequestParam(defaultValue = "0") double errorRate, @RequestParam(defaultValue = "false") boolean down) {
    Backend b = pool.all().stream().filter(x -> x.id() == id).findFirst()
        .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "No such server"));
    long ms = Math.max(0, Math.min(latencyMs, 10_000));
    double rate = Double.isNaN(errorRate) ? 0 : Math.max(0, Math.min(errorRate, 1));
    URI uri = URI.create(b.url() + "/chaos?latencyMs=" + ms + "&errorRate=" + rate + "&down=" + down);
    try {
      HttpResponse<String> r = client.send(HttpRequest.newBuilder(uri).timeout(Duration.ofSeconds(2)).POST(HttpRequest.BodyPublishers.noBody()).build(),
                                           HttpResponse.BodyHandlers.ofString());
      if (r.statusCode() / 100 != 2) throw new ResponseStatusException(HttpStatus.BAD_GATEWAY, "Backend has no chaos endpoint");
      return r.body();
    } catch (IOException e) { throw new ResponseStatusException(HttpStatus.BAD_GATEWAY, "Backend unreachable"); }
      catch (InterruptedException e) { Thread.currentThread().interrupt(); throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "Interrupted"); }
  }
}
