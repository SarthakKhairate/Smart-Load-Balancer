package com.lb.algo;
import com.lb.pool.Backend;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import org.springframework.stereotype.Component;
@Component
public class WeightedRoundRobinBalancer implements Balancer {
  private final AtomicInteger counter = new AtomicInteger();
  public String name(){ return "weighted-round-robin"; }
  public Backend pick(List<Backend> c, String ip){
    int total = 0;
    for (Backend b : c) total += b.weight();
    int n = Math.floorMod(counter.getAndIncrement(), total);
    for (Backend b : c) { n -= b.weight(); if (n < 0) return b; }
    return c.get(0);
  }
}
