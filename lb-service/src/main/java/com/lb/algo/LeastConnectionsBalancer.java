package com.lb.algo;
import com.lb.pool.Backend;
import java.util.List;
import java.util.concurrent.ThreadLocalRandom;
import org.springframework.stereotype.Component;

/** Picks the backend with the fewest in-flight requests; ties are broken randomly so idle servers share the load. */
@Component
public class LeastConnectionsBalancer implements Balancer {
  public String name(){ return "least-connections"; }
  public Backend pick(List<Backend> c, String ip){
    Backend best = null; int bestN = Integer.MAX_VALUE, ties = 0;
    for (Backend b : c) {
      int n = b.inflight.get();
      if (n < bestN) { best = b; bestN = n; ties = 1; }
      else if (n == bestN && ThreadLocalRandom.current().nextInt(++ties) == 0) best = b;   // reservoir sampling among ties
    }
    return best;
  }
}
