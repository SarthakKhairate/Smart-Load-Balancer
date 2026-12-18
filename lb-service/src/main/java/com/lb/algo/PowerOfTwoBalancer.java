package com.lb.algo;
import com.lb.pool.Backend;
import java.util.List;
import java.util.concurrent.ThreadLocalRandom;
import org.springframework.stereotype.Component;
/** Power of two choices: sample 2 random backends, take the less loaded. Near-optimal balance without global state. */
@Component
public class PowerOfTwoBalancer implements Balancer {
  public String name(){ return "power-of-two"; }
  public Backend pick(List<Backend> c, String ip){
    if (c.size() == 1) return c.get(0);
    var r = ThreadLocalRandom.current();
    int i = r.nextInt(c.size()), j = r.nextInt(c.size() - 1);
    if (j >= i) j++;
    Backend a = c.get(i), b = c.get(j);
    int cmp = Integer.compare(a.inflight.get(), b.inflight.get());
    if (cmp == 0) cmp = Double.compare(a.ewmaMs(), b.ewmaMs());
    return cmp <= 0 ? a : b;
  }
}
