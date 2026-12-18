package com.lb.algo;
import com.lb.pool.Backend;
import java.util.List;
public interface Balancer { String name(); Backend pick(List<Backend> candidates, String clientIp); }
