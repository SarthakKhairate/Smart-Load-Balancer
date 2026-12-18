package com.lb.config;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;
/** Empty password / secret => generated at startup (dev convenience; tokens die on restart). */
@ConfigurationProperties(prefix = "lb.security")
public record SecurityProperties(@DefaultValue("") String jwtSecret, @DefaultValue("admin") String adminUsername,
                                 @DefaultValue("") String adminPassword, @DefaultValue("60") long tokenTtlMinutes,
                                 @DefaultValue("true") boolean publicMetrics) {}
