package com.lb.model;
import jakarta.persistence.*;
import java.time.Instant;
import lombok.*;
@Entity @Getter @Setter @NoArgsConstructor
public class RequestLog {
  @Id @GeneratedValue(strategy = GenerationType.IDENTITY) private Long id;
  private String backendUrl, method, path;
  private int status;
  private long latencyMs;
  private Instant createdAt = Instant.now();
  public RequestLog(String backendUrl, String method, String path, int status, long latencyMs){
    this.backendUrl = backendUrl; this.method = method; this.path = path; this.status = status; this.latencyMs = latencyMs;
  }
}
