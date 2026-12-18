package com.lb.proxy;
import com.lb.pool.Backend;
import com.lb.pool.PoolManager;
import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.Gauge;
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.MultiGauge;
import io.micrometer.core.instrument.Tags;
import io.micrometer.core.instrument.Timer;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.TimeUnit;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/** Micrometer metrics, exposed at /actuator/prometheus. */
@Component
public class LbMetrics {
  private final MeterRegistry registry; private final PoolManager pool;
  private final Counter retries, rateLimited;
  private final Map<String, Timer> timers = new ConcurrentHashMap<>();
  private final MultiGauge inflight, healthy, circuit;

  public LbMetrics(MeterRegistry registry, PoolManager pool, RequestLogBuffer buffer){
    this.registry = registry; this.pool = pool;
    retries = Counter.builder("lb.retries").description("Requests retried on another backend").register(registry);
    rateLimited = Counter.builder("lb.rate.limited").description("Requests rejected with 429").register(registry);
    Gauge.builder("lb.pool.backends", () -> pool.available().size()).tag("state", "available").register(registry);
    Gauge.builder("lb.pool.backends", () -> pool.all().size()).tag("state", "total").register(registry);
    Gauge.builder("lb.logs.dropped", () -> buffer.dropped()).description("Request log entries dropped (queue full)").register(registry);
    inflight = MultiGauge.builder("lb.backend.inflight").register(registry);
    healthy = MultiGauge.builder("lb.backend.healthy").register(registry);
    circuit = MultiGauge.builder("lb.backend.circuit.state").description("0 closed, 1 half-open, 2 open").register(registry);
  }

  public void request(String backend, int status, long ms){
    registry.counter("lb.requests", "backend", backend, "status", (status / 100) + "xx").increment();
    timers.computeIfAbsent(backend, b -> Timer.builder("lb.request.duration").tag("backend", b).publishPercentileHistogram().register(registry))
          .record(ms, TimeUnit.MILLISECONDS);
  }
  public void rejected(int status){ registry.counter("lb.rejected", "status", String.valueOf(status)).increment(); }
  public void retry(){ retries.increment(); }
  public void rateLimited(){ rateLimited.increment(); }

  @Scheduled(fixedDelay = 2000)
  public void refresh(){
    List<MultiGauge.Row<?>> in = new ArrayList<>(), he = new ArrayList<>(), ci = new ArrayList<>();
    for (Backend b : pool.all()) {
      Tags tags = Tags.of("backend", b.url());
      in.add(MultiGauge.Row.of(tags, b, x -> x.inflight.get()));
      he.add(MultiGauge.Row.of(tags, b, x -> x.healthy() ? 1 : 0));
      ci.add(MultiGauge.Row.of(tags, b, x -> switch (x.circuit()) { case "open" -> 2; case "half-open" -> 1; default -> 0; }));
    }
    inflight.register(in, true); healthy.register(he, true); circuit.register(ci, true);
  }
}
