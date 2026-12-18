package com.lb.model;
import jakarta.persistence.*;
import java.time.Instant;
import lombok.*;
/** Persistent configuration only. Live health/traffic state lives in memory (pool.Backend). */
@Entity @Getter @Setter @NoArgsConstructor
public class BackendServer {
  @Id @GeneratedValue(strategy = GenerationType.IDENTITY) private Long id;
  @Column(unique = true, nullable = false) private String url;
  private boolean draining;
  private int weight = 1;
  private Instant createdAt = Instant.now();
  public BackendServer(String url){ this.url = url; }
}
