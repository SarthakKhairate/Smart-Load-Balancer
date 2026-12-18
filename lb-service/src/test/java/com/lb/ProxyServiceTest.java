package com.lb;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
import com.lb.algo.*;
import com.lb.config.LbProperties;
import com.lb.pool.*;
import com.lb.proxy.*;
import com.sun.net.httpserver.HttpServer;
import java.io.*;
import java.net.InetSocketAddress;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.*;
import org.springframework.mock.web.*;

class ProxyServiceTest {
  HttpServer live; final AtomicInteger hits = new AtomicInteger(); final AtomicInteger lastXff = new AtomicInteger();
  PoolManager pool = mock(PoolManager.class);

  @BeforeEach void up() throws IOException {
    live = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
    live.createContext("/hello", ex -> {
      hits.incrementAndGet();
      if (ex.getRequestHeaders().getFirst("X-Forwarded-For") != null) lastXff.incrementAndGet();
      byte[] b = "ok".getBytes(); ex.sendResponseHeaders(200, b.length);
      try (OutputStream o = ex.getResponseBody()) { o.write(b); }
    });
    live.start();
  }
  @AfterEach void down(){ live.stop(0); }

  ProxyService service(List<Backend> backends){
    when(pool.available()).thenReturn(backends);
    LbProperties props = new LbProperties(new LbProperties.Health(10000, "/health", 3, 2, 2000), new LbProperties.Proxy("round-robin", 1000, 5000, false),
        new LbProperties.Logs(100, 7), new LbProperties.Admin(true, List.of(), "http://localhost:3000"),
        new LbProperties.Resilience(5, 30000, 0, 20), new LbProperties.Registry(30000, ""));
    return new ProxyService(pool, new BalancerRegistry(List.of(new RoundRobinBalancer()), props), mock(RequestLogBuffer.class), props, mock(LbMetrics.class));
  }
  Backend dead(){ return new Backend(1, "http://127.0.0.1:1"); }
  Backend alive(){ return new Backend(2, "http://127.0.0.1:" + live.getAddress().getPort()); }

  @Test void getFailsOverWhenFirstBackendRefusesConnection() throws Exception {
    MockHttpServletRequest req = new MockHttpServletRequest("GET", "/lb/hello"); req.setRemoteAddr("10.0.0.1");
    MockHttpServletResponse resp = new MockHttpServletResponse();
    service(List.of(dead(), alive())).handle(req, resp);
    assertEquals(200, resp.getStatus()); assertEquals("ok", resp.getContentAsString()); assertEquals(1, hits.get());
    assertEquals(1, lastXff.get());                                   // X-Forwarded-For was added
    assertNotNull(resp.getHeader("X-Request-Id"));
  }
  @Test void postIsNeverRetriedOnAnotherBackend() throws Exception {
    MockHttpServletRequest req = new MockHttpServletRequest("POST", "/lb/hello"); req.setRemoteAddr("10.0.0.1");
    MockHttpServletResponse resp = new MockHttpServletResponse();
    service(List.of(dead(), alive())).handle(req, resp);
    assertEquals(502, resp.getStatus()); assertEquals(0, hits.get());
  }
  @Test void returns503WhenNoHealthyBackends() throws Exception {
    MockHttpServletResponse resp = new MockHttpServletResponse();
    service(List.of()).handle(new MockHttpServletRequest("GET", "/lb/hello"), resp);
    assertEquals(503, resp.getStatus());
  }
}
