package com.lb.pool;
import com.lb.config.LbProperties;
import com.lb.model.BackendServer;
import com.lb.repo.ServerRepo;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicLong;
import java.util.stream.Collectors;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ResponseStatusException;

/**
 * Pool = persisted servers (DB) + self-registered servers (in memory, expire without heartbeats).
 * The request path only reads an immutable snapshot.
 */
@Component
public class PoolManager {
  private final ServerRepo repo; private final long ttlMs;
  private volatile List<Backend> persisted = List.of();
  private final Map<String, Backend> dynamic = new ConcurrentHashMap<>();
  private final AtomicLong dynamicIds = new AtomicLong();
  private volatile List<Backend> snapshot = List.of();

  public PoolManager(ServerRepo repo, LbProperties props){ this.repo = repo; this.ttlMs = props.registry().ttlMs(); }

  public synchronized void reload(){
    Map<Long, Backend> old = persisted.stream().collect(Collectors.toMap(Backend::id, b -> b));
    List<Backend> next = new ArrayList<>();
    for (BackendServer e : repo.findAll(Sort.by("id"))) {
      Backend b = old.getOrDefault(e.getId(), new Backend(e.getId(), e.getUrl()));   // keep live state across reloads
      b.setDraining(e.isDraining()); b.setWeight(e.getWeight());
      next.add(b);
    }
    persisted = List.copyOf(next);
    rebuild();
  }
  private synchronized void rebuild(){
    List<Backend> l = new ArrayList<>(persisted); l.addAll(dynamic.values()); snapshot = List.copyOf(l);
  }
  public List<Backend> all(){ return snapshot; }
  public List<Backend> available(){ return snapshot.stream().filter(Backend::available).toList(); }

  public void add(String url){ add(url, 1); }
  public void add(String url, int weight){
    if (repo.existsByUrl(url)) throw new ResponseStatusException(HttpStatus.CONFLICT, "Server already registered");
    BackendServer e = new BackendServer(url); e.setWeight(weight);
    try { repo.save(e); } catch (DataIntegrityViolationException ex) { throw new ResponseStatusException(HttpStatus.CONFLICT, "Server already registered"); }
    reload();
  }
  public void remove(long id){
    if (id < 0) {
      if (dynamic.values().removeIf(b -> b.id() == id)) { rebuild(); return; }
      throw new ResponseStatusException(HttpStatus.NOT_FOUND, "No such server");
    }
    if (!repo.existsById(id)) throw new ResponseStatusException(HttpStatus.NOT_FOUND, "No such server");
    repo.deleteById(id); reload();
  }
  public void setDraining(long id, boolean draining){
    if (id < 0) {
      Backend b = dynamic.values().stream().filter(x -> x.id() == id).findFirst().orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "No such server"));
      b.setDraining(draining); return;
    }
    BackendServer e = repo.findById(id).orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "No such server"));
    e.setDraining(draining); repo.save(e); reload();
  }

  /** Called by backends that register themselves. Statically configured servers just get their timestamp refreshed. */
  public void heartbeat(String url, int weight){
    for (Backend p : persisted) if (p.url().equals(url)) { p.touch(); return; }
    Backend b = dynamic.get(url);
    if (b == null) {
      b = new Backend(-dynamicIds.incrementAndGet(), url); b.setDynamic(true); b.setWeight(weight); b.touch();
      dynamic.put(url, b); rebuild();
    } else { b.setWeight(weight); b.touch(); }
  }
  @Scheduled(fixedDelay = 5000)
  public void expireDynamic(){
    long cutoff = System.currentTimeMillis() - ttlMs;
    if (dynamic.values().removeIf(b -> b.lastHeartbeat() < cutoff)) rebuild();
  }
}
