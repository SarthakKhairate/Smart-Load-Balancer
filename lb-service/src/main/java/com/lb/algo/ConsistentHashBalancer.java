package com.lb.algo;
import com.lb.pool.Backend;
import java.util.List;
import org.springframework.stereotype.Component;
/** Rendezvous (highest-random-weight) hashing: same client -> same backend; removing a backend only remaps ITS clients. */
@Component
public class ConsistentHashBalancer implements Balancer {
  public String name(){ return "consistent-hash"; }
  public Backend pick(List<Backend> c, String ip){
    String key = ip == null ? "" : ip;
    Backend best = null; long bestScore = Long.MIN_VALUE;
    for (Backend b : c) {
      long h = (key + "|" + b.url()).hashCode();
      h *= 0x9E3779B97F4A7C15L; h ^= h >>> 32; h *= 0xC2B2AE3D27D4EB4FL; h ^= h >>> 29;
      if (best == null || h > bestScore) { best = b; bestScore = h; }
    }
    return best;
  }
}
