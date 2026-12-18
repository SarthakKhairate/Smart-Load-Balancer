package com.lb.pool;
import java.time.Instant;
import java.util.concurrent.atomic.*;

/** Live, in-memory view of one backend: health (hysteresis), circuit breaker, latency EWMA, counters. */
public final class Backend {
  private final long id; private final String url;
  private volatile boolean healthy = true, draining, dynamic;
  private volatile int weight = 1;
  private volatile Instant lastChecked;
  private volatile long lastHeartbeat = System.currentTimeMillis();
  private volatile double ewmaMs;
  private int fails, passes;                                  // guarded by this
  private final AtomicInteger breakerFailures = new AtomicInteger();
  private final AtomicBoolean trial = new AtomicBoolean();     // half-open: exactly one probe request at a time
  private volatile long openUntil;                             // 0 = closed
  public final AtomicInteger inflight = new AtomicInteger();
  public final LongAdder requests = new LongAdder(), errors = new LongAdder(), totalLatencyMs = new LongAdder();

  public Backend(long id, String url){ this.id = id; this.url = url; }
  public long id(){ return id; }
  public String url(){ return url; }
  public boolean healthy(){ return healthy; }
  public boolean draining(){ return draining; }
  public void setDraining(boolean d){ draining = d; }
  public int weight(){ return weight; }
  public void setWeight(int w){ weight = Math.max(1, w); }
  public boolean isDynamic(){ return dynamic; }
  public void setDynamic(boolean d){ dynamic = d; }
  public Instant lastChecked(){ return lastChecked; }
  public long lastHeartbeat(){ return lastHeartbeat; }
  public void touch(){ lastHeartbeat = System.currentTimeMillis(); }
  public double ewmaMs(){ return ewmaMs; }
  public void observeLatency(long ms){ double e = ewmaMs; ewmaMs = e == 0 ? ms : 0.8 * e + 0.2 * ms; }   // approximate under races, by design

  public boolean available(){ return healthy && !draining && !breakerOpen(); }

  // ---- circuit breaker: closed -> open (after N consecutive failures) -> half-open (one trial after cooldown) -> closed/open ----
  private boolean breakerOpen(){ long u = openUntil; return u != 0 && System.currentTimeMillis() < u; }
  public String circuit(){ long u = openUntil; return u == 0 ? "closed" : System.currentTimeMillis() < u ? "open" : "half-open"; }
  public boolean tryAcquire(){
    long u = openUntil;
    if (u == 0) return true;
    if (System.currentTimeMillis() < u) return false;
    return trial.compareAndSet(false, true);
  }
  public void onSuccess(){ breakerFailures.set(0); openUntil = 0; trial.set(false); }
  public void onFailure(int threshold, long cooldownMs){
    long now = System.currentTimeMillis();
    if (trial.getAndSet(false)) { openUntil = now + cooldownMs; return; }          // trial failed: re-open
    if (breakerFailures.incrementAndGet() >= threshold) { openUntil = now + cooldownMs; breakerFailures.set(0); }
  }

  /** Records one health probe. N consecutive failures => DOWN, M consecutive passes => UP. Returns true if state changed. */
  public synchronized boolean recordCheck(boolean ok, int failThreshold, int passThreshold){
    lastChecked = Instant.now();
    boolean before = healthy;
    if (ok) { fails = 0; if (++passes >= passThreshold) healthy = true; }
    else    { passes = 0; if (++fails >= failThreshold) healthy = false; }
    return before != healthy;
  }
}
