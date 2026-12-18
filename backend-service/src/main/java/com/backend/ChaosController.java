package com.backend;
import java.util.Map;
import org.springframework.web.bind.annotation.*;
@RestController
public class ChaosController {
  private final ChaosFilter chaos;
  public ChaosController(ChaosFilter chaos){ this.chaos = chaos; }
  @GetMapping("/chaos") public Map<String, Object> state(){ return Map.of("latencyMs", chaos.latencyMs, "errorRate", chaos.errorRate, "down", chaos.down); }
  /** e.g. POST /chaos?latencyMs=800   |   /chaos?errorRate=0.3   |   /chaos?down=true   |   /chaos (resets everything) */
  @PostMapping("/chaos")
  public Map<String, Object> set(@RequestParam(defaultValue = "0") long latencyMs, @RequestParam(defaultValue = "0") double errorRate, @RequestParam(defaultValue = "false") boolean down){
    chaos.latencyMs = Math.max(0, latencyMs); chaos.errorRate = Math.min(1, Math.max(0, errorRate)); chaos.down = down;
    return state();
  }
}
