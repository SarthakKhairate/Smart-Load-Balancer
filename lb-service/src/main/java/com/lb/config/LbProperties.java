package com.lb.config;
import java.util.List;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

@ConfigurationProperties(prefix = "lb")
public record LbProperties(@DefaultValue Health health, @DefaultValue Proxy proxy, @DefaultValue Logs logs, @DefaultValue Admin admin,
                           @DefaultValue Resilience resilience, @DefaultValue Registry registry) {
  public record Health(@DefaultValue("10000") long periodMs, @DefaultValue("/health") String path,
                       @DefaultValue("3") int failThreshold, @DefaultValue("2") int passThreshold, @DefaultValue("2000") long timeoutMs) {}
  public record Proxy(@DefaultValue("round-robin") String algorithm, @DefaultValue("3000") long connectTimeoutMs,
                      @DefaultValue("30000") long requestTimeoutMs, @DefaultValue("false") boolean exposeServedBy) {}
  public record Logs(@DefaultValue("10000") int queueSize, @DefaultValue("7") int retentionDays) {}
  public record Admin(@DefaultValue("true") boolean allowPrivateAddresses, @DefaultValue List<String> seedServers,
                      @DefaultValue("http://localhost:3000") String corsOrigin) {}
  public record Resilience(@DefaultValue("5") int failureThreshold, @DefaultValue("30000") long cooldownMs,
                           @DefaultValue("0") double rateLimitPerSecond, @DefaultValue("20") double rateLimitBurst) {}
  public record Registry(@DefaultValue("30000") long ttlMs, @DefaultValue("") String token) {}
}
