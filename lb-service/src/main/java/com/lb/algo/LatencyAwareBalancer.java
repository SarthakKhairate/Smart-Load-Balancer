package com.lb.algo;
import com.lb.pool.Backend;
import java.util.*;
import org.springframework.stereotype.Component;
/** Picks the backend with the lowest (EWMA latency x (in-flight + 1)) score, so slow servers get less traffic. */
@Component
public class LatencyAwareBalancer implements Balancer {
  public String name(){ return "latency-aware"; }
  public Backend pick(List<Backend> c, String ip){
    return Collections.min(c, Comparator.comparingDouble(b -> (b.ewmaMs() + 1) * (b.inflight.get() + 1)));
  }
}
