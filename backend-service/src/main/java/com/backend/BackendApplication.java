package com.backend;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.web.bind.annotation.*;

@org.springframework.scheduling.annotation.EnableScheduling @SpringBootApplication @RestController
public class BackendApplication {
  @Value("${server.port}") String port;
  public static void main(String[] a){ SpringApplication.run(BackendApplication.class, a); }
  @GetMapping("/health") public String health(){ return "OK"; }
  @GetMapping("/hello") public String hello(){ return "Hello from backend on port " + port; }
}
