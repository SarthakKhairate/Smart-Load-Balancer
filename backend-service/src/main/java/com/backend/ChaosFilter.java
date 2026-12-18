package com.backend;
import jakarta.servlet.*;
import jakarta.servlet.http.*;
import java.io.IOException;
import java.util.concurrent.ThreadLocalRandom;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

/** Failure injection for demos: added latency, random 500s, or "down" (503 everywhere, including /health). */
@Component
public class ChaosFilter extends OncePerRequestFilter {
  volatile long latencyMs; volatile double errorRate; volatile boolean down;

  @Override protected void doFilterInternal(HttpServletRequest req, HttpServletResponse resp, FilterChain chain) throws ServletException, IOException {
    String path = req.getRequestURI();
    if (path.startsWith("/chaos")) { chain.doFilter(req, resp); return; }
    if (down) { resp.sendError(503, "chaos: down"); return; }
    if (path.equals("/health")) { chain.doFilter(req, resp); return; }
    if (latencyMs > 0) { try { Thread.sleep(latencyMs); } catch (InterruptedException e) { Thread.currentThread().interrupt(); } }
    if (errorRate > 0 && ThreadLocalRandom.current().nextDouble() < errorRate) { resp.sendError(500, "chaos: injected error"); return; }
    chain.doFilter(req, resp);
  }
}
