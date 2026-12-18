package com.lb.proxy;
import com.lb.config.LbProperties;
import com.lb.pool.*;
import java.net.URI;
import java.net.http.*;
import java.time.Duration;
import java.util.List;
import java.util.concurrent.Executors;
import org.slf4j.*;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/** Probes every backend in parallel. N consecutive failures => DOWN, M consecutive passes => UP (no flapping). */
@Component
public class HealthChecker {
  private static final Logger log = LoggerFactory.getLogger(HealthChecker.class);
  private final PoolManager pool; private final LbProperties.Health cfg; private final HttpClient client;
  public HealthChecker(PoolManager pool, LbProperties props){
    this.pool = pool; this.cfg = props.health();
    this.client = HttpClient.newBuilder().version(HttpClient.Version.HTTP_1_1).connectTimeout(Duration.ofMillis(cfg.timeoutMs())).build();
  }

  @Scheduled(fixedDelayString = "${lb.health.period-ms:10000}")
  public void checkAll(){
    List<Backend> all = pool.all();
    if (all.isEmpty()) return;
    try (var ex = Executors.newVirtualThreadPerTaskExecutor()) { for (Backend b : all) ex.submit(() -> check(b)); }
  }

  private void check(Backend b){
    boolean ok;
    try {
      ok = client.send(HttpRequest.newBuilder(URI.create(b.url() + cfg.path())).timeout(Duration.ofMillis(cfg.timeoutMs())).GET().build(),
                       HttpResponse.BodyHandlers.discarding()).statusCode() == 200;
    } catch (InterruptedException e) { Thread.currentThread().interrupt(); return; }
      catch (Exception e) { ok = false; }
    if (b.recordCheck(ok, cfg.failThreshold(), cfg.passThreshold())) log.info("{} is now {}", b.url(), b.healthy() ? "HEALTHY" : "DOWN");
  }
}
