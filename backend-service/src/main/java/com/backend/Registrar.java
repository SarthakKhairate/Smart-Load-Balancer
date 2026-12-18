package com.backend;
import java.net.URI;
import java.net.http.*;
import java.time.Duration;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/** Registers this instance with the load balancer every 5s (only if lb.register-url and lb.self-url are set). */
@Component
public class Registrar {
  @Value("${lb.register-url:}") String lbUrl;
  @Value("${lb.self-url:}") String selfUrl;
  @Value("${lb.token:}") String token;
  @Value("${lb.weight:1}") int weight;
  private final HttpClient client = HttpClient.newHttpClient();

  @Scheduled(initialDelay = 3000, fixedDelay = 5000)
  public void beat(){
    if (lbUrl.isBlank() || selfUrl.isBlank()) return;
    try {
      HttpRequest.Builder rb = HttpRequest.newBuilder(URI.create(lbUrl + "/api/registry/heartbeat")).timeout(Duration.ofSeconds(2))
          .header("Content-Type", "application/json")
          .POST(HttpRequest.BodyPublishers.ofString("{\"url\":\"" + selfUrl + "\",\"weight\":" + weight + "}"));
      if (!token.isBlank()) rb.header("X-Registry-Token", token);
      client.send(rb.build(), HttpResponse.BodyHandlers.discarding());
    } catch (Exception ignored) { /* LB may be down; keep trying */ }
  }
}
