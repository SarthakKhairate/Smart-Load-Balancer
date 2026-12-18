package com.lb.proxy;
import com.lb.config.LbProperties;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
/** Per-client-IP token bucket. rate-limit-per-second = 0 disables it. */
@Component
public class RateLimiter {
  private static final class Bucket { double tokens; long last = System.nanoTime(); Bucket(double t){ tokens = t; } }
  private final double rate, burst;
  private final Map<String, Bucket> buckets = new ConcurrentHashMap<>();
  public RateLimiter(LbProperties props){ rate = props.resilience().rateLimitPerSecond(); burst = Math.max(1, props.resilience().rateLimitBurst()); }

  public boolean allow(String key){
    if (rate <= 0) return true;
    Bucket b = buckets.computeIfAbsent(key, k -> new Bucket(burst));
    synchronized (b) {
      long now = System.nanoTime();
      b.tokens = Math.min(burst, b.tokens + (now - b.last) / 1e9 * rate);
      b.last = now;
      if (b.tokens >= 1) { b.tokens -= 1; return true; }
      return false;
    }
  }
  @Scheduled(fixedDelay = 60000)
  public void evictIdle(){ long now = System.nanoTime(); buckets.entrySet().removeIf(e -> now - e.getValue().last > 60_000_000_000L); }
}
