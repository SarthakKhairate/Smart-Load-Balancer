package com.lb.proxy;
import com.lb.algo.BalancerRegistry;
import com.lb.config.LbProperties;
import com.lb.model.RequestLog;
import com.lb.pool.*;
import jakarta.servlet.http.*;
import java.io.*;
import java.net.*;
import java.net.http.*;
import java.net.http.HttpClient.Redirect;
import java.net.http.HttpClient.Version;
import java.time.Duration;
import java.util.*;
import org.slf4j.*;
import org.springframework.stereotype.Service;

/**
 * Streaming reverse proxy.
 * - forwards all end-to-end headers (both directions), adds X-Forwarded-* and X-Request-Id
 * - fails over ONLY on connect failures, and only for idempotent methods (never silently re-sends a POST)
 * - timeouts / mid-stream errors are not retried
 */
@Service
public class ProxyService {
  private static final Logger log = LoggerFactory.getLogger(ProxyService.class);
  private static final Set<String> HOP = Set.of("connection","keep-alive","proxy-authenticate","proxy-authorization","te","trailer","transfer-encoding","upgrade");
  private static final Set<String> SKIP_REQ = new HashSet<>(List.of("host","content-length","expect","x-forwarded-for","x-forwarded-proto","x-request-id"));
  static { SKIP_REQ.addAll(HOP); }
  private static final Set<String> IDEMPOTENT = Set.of("GET","HEAD","OPTIONS");
  private static final int MAX_ATTEMPTS = 3;
  private final java.util.concurrent.atomic.LongAdder totalRequests = new java.util.concurrent.atomic.LongAdder(), retries = new java.util.concurrent.atomic.LongAdder();

  private final PoolManager pool; private final BalancerRegistry balancers; private final RequestLogBuffer buffer; private final LbProperties props; private final LbMetrics metrics;
  private final HttpClient client;

  public ProxyService(PoolManager pool, BalancerRegistry balancers, RequestLogBuffer buffer, LbProperties props, LbMetrics metrics){
    this.metrics = metrics; this.pool = pool; this.balancers = balancers; this.buffer = buffer; this.props = props;
    this.client = HttpClient.newBuilder().version(Version.HTTP_1_1).followRedirects(Redirect.NEVER)
        .connectTimeout(Duration.ofMillis(props.proxy().connectTimeoutMs())).build();
  }

  public void handle(HttpServletRequest req, HttpServletResponse resp) throws IOException {
    try { doHandle(req, resp); } finally { MDC.remove("requestId"); }
  }

  private void doHandle(HttpServletRequest req, HttpServletResponse resp) throws IOException {
    totalRequests.increment();
    String requestId = Optional.ofNullable(req.getHeader("X-Request-Id")).filter(s -> !s.isBlank()).orElseGet(() -> UUID.randomUUID().toString());
    resp.setHeader("X-Request-Id", requestId);
    MDC.put("requestId", requestId);                       // appears in every log line of this request
    String path = req.getRequestURI().substring("/lb".length());
    if (path.isEmpty()) path = "/";
    if (req.getQueryString() != null) path += "?" + req.getQueryString();

    List<Backend> candidates = new ArrayList<>(pool.available());
    if (candidates.isEmpty()) { metrics.rejected(503); resp.sendError(503, "No healthy backend servers"); return; }
    boolean idempotent = IDEMPOTENT.contains(req.getMethod());

    for (int attempt = 0; attempt < MAX_ATTEMPTS && !candidates.isEmpty(); attempt++) {
      Backend b = balancers.current().pick(candidates, req.getRemoteAddr());
      if (!b.tryAcquire()) { candidates.remove(b); continue; }       // circuit open / half-open trial already taken
      long t0 = System.nanoTime();
      b.inflight.incrementAndGet();
      try {
        HttpResponse<InputStream> r;
        try {
          r = client.send(buildRequest(req, b, path, requestId), HttpResponse.BodyHandlers.ofInputStream());
        } catch (ConnectException | HttpConnectTimeoutException e) {      // request never reached the server
          b.errors.increment(); b.onFailure(props.resilience().failureThreshold(), props.resilience().cooldownMs()); passiveFailure(b); candidates.remove(b);
          if (!idempotent || !retryAllowed()) break;
          retries.increment(); metrics.retry();
          continue;
        } catch (IllegalArgumentException e) { resp.sendError(400, "Invalid request URI"); return; }
          catch (IOException e) { b.errors.increment(); b.onFailure(props.resilience().failureThreshold(), props.resilience().cooldownMs()); log.warn("{} upstream error: {}", b.url(), e.toString()); metrics.rejected(502); resp.sendError(502, "Upstream error"); return; }
          catch (InterruptedException e) { Thread.currentThread().interrupt(); resp.sendError(503); return; }

        resp.setStatus(r.statusCode());
        r.headers().map().forEach((k, vs) -> { if (!HOP.contains(k.toLowerCase())) vs.forEach(v -> resp.addHeader(k, v)); });
        if (props.proxy().exposeServedBy()) resp.setHeader("X-Served-By", b.url());
        try (InputStream in = r.body()) { in.transferTo(resp.getOutputStream()); }
        catch (IOException e) { log.debug("Stream interrupted for {}: {}", b.url(), e.toString()); }
        record(b, req.getMethod(), path, r.statusCode(), (System.nanoTime() - t0) / 1_000_000);
        return;
      } finally { b.inflight.decrementAndGet(); }
    }
    if (!resp.isCommitted()) { metrics.rejected(502); resp.sendError(502, "No backend reachable"); }
  }

  private HttpRequest buildRequest(HttpServletRequest req, Backend b, String path, String requestId) {
    HttpRequest.Builder rb = HttpRequest.newBuilder(URI.create(b.url() + path)).timeout(Duration.ofMillis(props.proxy().requestTimeoutMs()));
    for (Enumeration<String> names = req.getHeaderNames(); names != null && names.hasMoreElements(); ) {
      String name = names.nextElement();
      if (SKIP_REQ.contains(name.toLowerCase())) continue;
      for (Enumeration<String> vs = req.getHeaders(name); vs.hasMoreElements(); ) rb.header(name, vs.nextElement());
    }
    String xff = req.getHeader("X-Forwarded-For");
    rb.header("X-Forwarded-For", xff == null || xff.isBlank() ? req.getRemoteAddr() : xff + ", " + req.getRemoteAddr());
    rb.header("X-Forwarded-Proto", req.getScheme());
    rb.header("X-Request-Id", requestId);

    long len = req.getContentLengthLong();
    boolean hasBody = len > 0 || req.getHeader("Transfer-Encoding") != null;
    HttpRequest.BodyPublisher body = HttpRequest.BodyPublishers.noBody();
    if (hasBody) {
      body = HttpRequest.BodyPublishers.ofInputStream(() -> { try { return req.getInputStream(); } catch (IOException e) { throw new UncheckedIOException(e); } });
      if (len > 0) body = HttpRequest.BodyPublishers.fromPublisher(body, len);
    }
    return rb.method(req.getMethod(), body).build();
  }

  /** Retry budget: retries may not exceed ~20% of traffic (min 10), so a failing pool can't be hammered by retry storms. */
  private boolean retryAllowed() { return retries.sum() < Math.max(10, totalRequests.sum() / 5); }

  private void passiveFailure(Backend b) {
    var h = props.health();
    if (b.recordCheck(false, h.failThreshold(), h.passThreshold())) log.warn("{} marked DOWN (connect failures)", b.url());
  }

  private void record(Backend b, String method, String path, int status, long ms) {
    log.info("{} {} -> {} [{}] {}ms", method, path, b.url(), status, ms);
    metrics.request(b.url(), status, ms);
    b.requests.increment(); b.totalLatencyMs.add(ms); b.observeLatency(ms);
    if (status >= 500) { b.errors.increment(); b.onFailure(props.resilience().failureThreshold(), props.resilience().cooldownMs()); }
    else b.onSuccess();
    buffer.offer(new RequestLog(b.url(), method, path.length() > 2000 ? path.substring(0, 2000) : path, status, ms));
  }
}
