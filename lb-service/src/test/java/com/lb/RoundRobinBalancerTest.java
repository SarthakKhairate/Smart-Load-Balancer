package com.lb;
import static org.junit.jupiter.api.Assertions.*;
import com.lb.algo.*;
import com.lb.pool.Backend;
import java.util.List;
import org.junit.jupiter.api.Test;
class RoundRobinBalancerTest {
  @Test void cyclesThroughAllBackendsEvenly() {
    List<Backend> c = List.of(new Backend(1, "a"), new Backend(2, "b"), new Backend(3, "c"));
    RoundRobinBalancer rr = new RoundRobinBalancer();
    for (int i = 0; i < 6; i++) assertEquals(c.get(i % 3), rr.pick(c, "ip"));
  }
  @Test void leastConnectionsPicksIdleBackend() {
    Backend busy = new Backend(1, "a"), idle = new Backend(2, "b");
    busy.inflight.set(5);
    assertSame(idle, new LeastConnectionsBalancer().pick(List.of(busy, idle), "ip"));
  }
  @Test void healthNeedsConsecutiveFailuresAndPassesToChange() {
    Backend b = new Backend(1, "a");
    assertFalse(b.recordCheck(false, 3, 2)); assertFalse(b.recordCheck(false, 3, 2)); assertTrue(b.healthy());
    assertTrue(b.recordCheck(false, 3, 2)); assertFalse(b.healthy());          // 3rd failure -> DOWN
    assertFalse(b.recordCheck(true, 3, 2)); assertFalse(b.healthy());          // 1 pass is not enough
    assertTrue(b.recordCheck(true, 3, 2)); assertTrue(b.healthy());            // 2nd pass -> UP
  }
}
