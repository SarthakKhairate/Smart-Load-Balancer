package com.lb;
import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.lb.security.LoginThrottle;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.actuate.observability.AutoConfigureObservability;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

@SpringBootTest(properties = {
    "spring.datasource.url=jdbc:h2:mem:sectest;DB_CLOSE_DELAY=-1",
    "lb.security.admin-password=test-password-123",
    "lb.security.jwt-secret=0123456789abcdef0123456789abcdef",
    "lb.admin.seed-servers="})
@AutoConfigureMockMvc
@AutoConfigureObservability   // metrics exporters (Prometheus) are disabled in tests unless enabled
class SecurityTest {
  @Autowired MockMvc mvc;
  @Autowired LoginThrottle throttle;
  @BeforeEach void resetThrottle() { throttle.reset("127.0.0.1"); }
  static final String CREDS = "{\"username\":\"admin\",\"password\":\"test-password-123\"}";

  String login() throws Exception {
    String body = mvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON).content(CREDS))
        .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
    return new ObjectMapper().readTree(body).get("token").asText();
  }

  @Test void adminApiRequiresToken() throws Exception {
    mvc.perform(get("/api/servers")).andExpect(status().isUnauthorized());
    mvc.perform(get("/api/servers").header("Authorization", "Bearer not-a-real-token")).andExpect(status().isUnauthorized());
  }
  @Test void wrongPasswordIsRejected() throws Exception {
    mvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON).content("{\"username\":\"admin\",\"password\":\"nope\"}"))
        .andExpect(status().isUnauthorized());
  }
  @Test void validTokenGrantsAccess() throws Exception {
    mvc.perform(get("/api/servers").header("Authorization", "Bearer " + login())).andExpect(status().isOk());
  }
  @Test void proxyPathIsPublic() throws Exception {
    // 502/503 proves the request got past security (401/403 would mean it was blocked)
    int s = mvc.perform(get("/lb/hello")).andReturn().getResponse().getStatus();
    assertTrue(s == 502 || s == 503, "unexpected status " + s);
  }
  @Test void heartbeatIsPublicBecauseItHasItsOwnToken() throws Exception {
    mvc.perform(post("/api/registry/heartbeat").contentType(MediaType.APPLICATION_JSON).content("{\"url\":\"http://localhost:9999\"}"))
        .andExpect(status().isNoContent());
  }
  @Test void prometheusEndpointIsPublicButOtherActuatorEndpointsAreNot() throws Exception {
    mvc.perform(get("/actuator/prometheus")).andExpect(status().isOk());
    mvc.perform(get("/actuator/metrics")).andExpect(status().isUnauthorized());
  }
  @Test void chaosEndpointNeedsTokenAndKnownServer() throws Exception {
    mvc.perform(post("/api/servers/1/chaos")).andExpect(status().isUnauthorized());
    mvc.perform(post("/api/servers/999999/chaos").header("Authorization", "Bearer " + login())).andExpect(status().isNotFound());
  }
  @Test void bruteForceIsThrottled() throws Exception {
    for (int i = 0; i < 5; i++)
      mvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON).content("{\"username\":\"admin\",\"password\":\"bad" + i + "\"}")).andExpect(status().isUnauthorized());
    mvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON).content(CREDS)).andExpect(status().isTooManyRequests());
  }
}
