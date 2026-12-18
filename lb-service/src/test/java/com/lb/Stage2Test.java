package com.lb;
import static org.junit.jupiter.api.Assertions.*;
import com.lb.algo.*;
import com.lb.config.LbProperties;
import com.lb.pool.Backend;
import com.lb.proxy.RateLimiter;
import java.util.*;
import org.junit.jupiter.api.Test;

class Stage2Test {
  static LbProperties props(double rate, double burst){
    return new LbProperties(new LbProperties.Health(10000, "/health", 3, 2, 2000), new LbProperties.Proxy("round-robin", 1000, 5000, false),
        new LbProperties.Logs(100, 7), new LbProperties.Admin(true, List.of(), "http://localhost:3000"),
        new LbProperties.Resilience(5, 30000, rate, burst), new LbProperties.Registry(30000, ""));
  }
  @Test void weightedRoundRobinRespectsWeights() {
    Backend a = new Backend(1, "a"), b = new Backend(2, "b"); a.setWeight(3);
    var w = new WeightedRoundRobinBalancer(); int na = 0;
    for (int i = 0; i < 8; i++) if (w.pick(List.of(a, b), "ip") == a) na++;
    assertEquals(6, na);
  }
  @Test void leastConnectionsSpreadsLoadWhenAllBackendsAreIdle() {
    Backend a = new Backend(1, "a"), b = new Backend(2, "b");
    var lc = new LeastConnectionsBalancer(); Set<Backend> seen = new HashSet<>();
    for (int i = 0; i < 200; i++) seen.add(lc.pick(List.of(a, b), "ip"));
    assertEquals(2, seen.size());                                  // both were used, not always the first
  }
  @Test void powerOfTwoAvoidsTheBusyBackend() {
    Backend busy = new Backend(1, "a"), idle = new Backend(2, "b"); busy.inflight.set(10);
    var p = new PowerOfTwoBalancer();
    for (int i = 0; i < 50; i++) assertSame(idle, p.pick(List.of(busy, idle), "ip"));
  }
  @Test void latencyAwarePrefersFasterBackend() {
    Backend slow = new Backend(1, "a"), fast = new Backend(2, "b"); slow.observeLatency(500); fast.observeLatency(20);
    assertSame(fast, new LatencyAwareBalancer().pick(List.of(slow, fast), "ip"));
  }
  @Test void consistentHashIsStickyAndOnlyRemapsRemovedBackendsClients() {
    List<Backend> all = new ArrayList<>(); for (int i = 0; i < 5; i++) all.add(new Backend(i, "http://s" + i));
    var h = new ConsistentHashBalancer();
    Backend removed = all.get(0); List<Backend> rest = new ArrayList<>(all); rest.remove(removed);
    for (int i = 0; i < 300; i++) {
      String ip = "10.0.0." + i;
      Backend before = h.pick(all, ip);
      assertSame(before, h.pick(all, ip));                       // sticky
      if (before != removed) assertSame(before, h.pick(rest, ip)); // unaffected clients stay put
    }
  }
  @Test void circuitBreakerOpensThenAllowsSingleTrial() throws Exception {
    Backend b = new Backend(1, "a");
    b.onFailure(2, 60000); assertTrue(b.available());
    b.onFailure(2, 60000); assertFalse(b.available()); assertEquals("open", b.circuit());

    Backend c = new Backend(2, "c");
    c.onFailure(1, 1); Thread.sleep(10);
    assertTrue(c.available()); assertEquals("half-open", c.circuit());
    assertTrue(c.tryAcquire()); assertFalse(c.tryAcquire());      // only one trial request
    c.onSuccess(); assertEquals("closed", c.circuit());
  }
  @Test void failedTrialReopensCircuit() throws Exception {
    Backend c = new Backend(1, "c"); c.onFailure(1, 1); Thread.sleep(10);
    assertTrue(c.tryAcquire()); c.onFailure(1, 60000);
    assertEquals("open", c.circuit());
  }
  @Test void rateLimiterAllowsBurstThenRejects() {
    RateLimiter rl = new RateLimiter(props(1, 2));
    assertTrue(rl.allow("x")); assertTrue(rl.allow("x")); assertFalse(rl.allow("x")); assertTrue(rl.allow("y"));
    assertTrue(new RateLimiter(props(0, 0)).allow("x"));           // 0 = disabled
  }
}
