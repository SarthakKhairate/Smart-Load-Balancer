package com.lb.admin;
import com.lb.algo.BalancerRegistry;
import com.lb.model.RequestLog;
import com.lb.pool.*;
import com.lb.repo.LogRepo;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import java.time.Instant;
import java.util.*;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

@RestController @RequestMapping("/api")
public class AdminController {
  public record ServerView(long id, String url, boolean healthy, boolean draining, int inflight, Instant lastChecked, int weight, String circuit, boolean dynamic) {}
  public record AddServerRequest(@NotBlank @Size(max = 512) String url, @Min(1) @Max(100) Integer weight) {}
  public record DrainRequest(boolean draining) {}
  public record AlgorithmRequest(@NotBlank String name) {}

  private final PoolManager pool; private final LogRepo logs; private final UrlValidator validator; private final BalancerRegistry balancers;
  public AdminController(PoolManager p, LogRepo l, UrlValidator v, BalancerRegistry b){ pool = p; logs = l; validator = v; balancers = b; }

  @GetMapping("/servers")
  public List<ServerView> servers(){
    return pool.all().stream().map(b -> new ServerView(b.id(), b.url(), b.healthy(), b.draining(), b.inflight.get(), b.lastChecked(), b.weight(), b.circuit(), b.isDynamic())).toList();
  }
  @PostMapping("/servers") @ResponseStatus(HttpStatus.CREATED)
  public void add(@Valid @RequestBody AddServerRequest req){ pool.add(validator.normalize(req.url()), req.weight() == null ? 1 : req.weight()); }
  @DeleteMapping("/servers/{id}") @ResponseStatus(HttpStatus.NO_CONTENT)
  public void remove(@PathVariable long id){ pool.remove(id); }
  @PutMapping("/servers/{id}/draining")
  public void drain(@PathVariable long id, @RequestBody DrainRequest req){ pool.setDraining(id, req.draining()); }

  @GetMapping("/logs") public List<RequestLog> recent(){ return logs.findTop50ByOrderByIdDesc(); }

  @GetMapping("/stats")
  public List<Map<String, Object>> stats(){
    List<Map<String, Object>> out = new ArrayList<>();
    for (Backend b : pool.all()) {
      long n = b.requests.sum();
      out.add(Map.of("backend", b.url(), "requests", n, "errors", b.errors.sum(), "avgLatencyMs", n == 0 ? 0 : b.totalLatencyMs.sum() / n));
    }
    return out;
  }

  @GetMapping("/algorithm") public Map<String, Object> algorithm(){ return Map.of("current", balancers.current().name(), "available", balancers.names()); }
  @PutMapping("/algorithm")
  public void setAlgorithm(@Valid @RequestBody AlgorithmRequest req){
    try { balancers.select(req.name()); } catch (IllegalArgumentException e) { throw new ResponseStatusException(HttpStatus.BAD_REQUEST, e.getMessage()); }
  }
}
