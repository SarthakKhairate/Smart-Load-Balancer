package com.lb.security;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
/** Max 5 failed logins per IP per minute. */
@Component
public class LoginThrottle {
  private static final int MAX = 5; private static final long WINDOW_MS = 60_000;
  private final Map<String, long[]> failures = new ConcurrentHashMap<>();   // ip -> {count, windowStart}
  public boolean blocked(String ip){ long[] e = failures.get(ip); return e != null && System.currentTimeMillis() - e[1] < WINDOW_MS && e[0] >= MAX; }
  public void fail(String ip){
    failures.compute(ip, (k, e) -> { long now = System.currentTimeMillis();
      if (e == null || now - e[1] >= WINDOW_MS) return new long[]{1, now}; e[0]++; return e; });
  }
  public void reset(String ip){ failures.remove(ip); }
  @Scheduled(fixedDelay = 60000)
  public void evict(){ long now = System.currentTimeMillis(); failures.entrySet().removeIf(e -> now - e.getValue()[1] >= WINDOW_MS); }
}
