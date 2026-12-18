package com.lb.proxy;
import jakarta.servlet.http.*;
import java.io.IOException;
import org.springframework.web.bind.annotation.*;
@RestController
public class ProxyController {
  private final ProxyService proxy; private final RateLimiter limiter; private final LbMetrics metrics;
  public ProxyController(ProxyService proxy, RateLimiter limiter, LbMetrics metrics){ this.proxy = proxy; this.limiter = limiter; this.metrics = metrics; }
  /** Everything under /lb/** is rate limited per client, then balanced across healthy backends. */
  @RequestMapping("/lb/**")
  public void forward(HttpServletRequest req, HttpServletResponse resp) throws IOException {
    if (!limiter.allow(req.getRemoteAddr())) { metrics.rateLimited(); resp.setHeader("Retry-After", "1"); resp.sendError(429, "Rate limit exceeded"); return; }
    proxy.handle(req, resp);
  }
}
