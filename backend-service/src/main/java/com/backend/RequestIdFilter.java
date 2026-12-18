package com.backend;
import jakarta.servlet.*;
import jakarta.servlet.http.*;
import java.io.IOException;
import org.slf4j.*;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

/** Puts the load balancer's X-Request-Id into the log context, so one request can be followed across both services. */
@Component @Order(Ordered.HIGHEST_PRECEDENCE)
public class RequestIdFilter extends OncePerRequestFilter {
  private static final Logger log = LoggerFactory.getLogger(RequestIdFilter.class);
  @Override protected void doFilterInternal(HttpServletRequest req, HttpServletResponse resp, FilterChain chain) throws ServletException, IOException {
    String id = req.getHeader("X-Request-Id");
    if (id != null) MDC.put("requestId", id);
    try {
      chain.doFilter(req, resp);
      if (!req.getRequestURI().equals("/health")) log.info("{} {} -> {}", req.getMethod(), req.getRequestURI(), resp.getStatus());
    } finally { MDC.remove("requestId"); }
  }
}
