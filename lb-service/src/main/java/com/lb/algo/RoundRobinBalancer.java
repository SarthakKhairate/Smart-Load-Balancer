package com.lb.algo;
import com.lb.pool.Backend;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import org.springframework.stereotype.Component;
@Component
public class RoundRobinBalancer implements Balancer {
  private final AtomicInteger counter = new AtomicInteger();
  public String name(){ return "round-robin"; }
  public Backend pick(List<Backend> c, String ip){ return c.get(Math.floorMod(counter.getAndIncrement(), c.size())); }
}
