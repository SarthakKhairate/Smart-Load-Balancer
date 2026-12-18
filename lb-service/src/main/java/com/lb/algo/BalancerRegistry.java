package com.lb.algo;
import com.lb.config.LbProperties;
import java.util.*;
import java.util.stream.Collectors;
import org.springframework.stereotype.Component;
/** Holds all algorithms; the active one can be switched at runtime. */
@Component
public class BalancerRegistry {
  private final Map<String, Balancer> all;
  private volatile Balancer current;
  public BalancerRegistry(List<Balancer> balancers, LbProperties props){
    all = balancers.stream().collect(Collectors.toMap(Balancer::name, b -> b, (a, b) -> a, LinkedHashMap::new));
    current = all.getOrDefault(props.proxy().algorithm(), all.get("round-robin"));
  }
  public Balancer current(){ return current; }
  public Set<String> names(){ return all.keySet(); }
  public void select(String name){
    Balancer b = all.get(name);
    if (b == null) throw new IllegalArgumentException("Unknown algorithm: " + name + " (available: " + all.keySet() + ")");
    current = b;
  }
}
