package com.lb;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
import com.lb.pool.*;
import com.lb.proxy.*;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import java.util.List;
import org.junit.jupiter.api.Test;

class LbMetricsTest {
  @Test void recordsRequestsLatencyAndRejections() {
    var reg = new SimpleMeterRegistry();
    var m = new LbMetrics(reg, mock(PoolManager.class), mock(RequestLogBuffer.class));
    m.request("http://a", 200, 12); m.request("http://a", 503, 30); m.rejected(503); m.retry(); m.rateLimited();
    assertEquals(1, reg.get("lb.requests").tag("status", "2xx").counter().count());
    assertEquals(1, reg.get("lb.requests").tag("status", "5xx").counter().count());
    assertEquals(2, reg.get("lb.request.duration").tag("backend", "http://a").timer().count());
    assertEquals(1, reg.get("lb.rejected").tag("status", "503").counter().count());
    assertEquals(1, reg.get("lb.retries").counter().count());
    assertEquals(1, reg.get("lb.rate.limited").counter().count());
  }
  @Test void refreshPublishesPerBackendGauges() {
    var reg = new SimpleMeterRegistry();
    PoolManager pool = mock(PoolManager.class);
    Backend b = new Backend(1, "http://a"); b.inflight.set(3); b.onFailure(1, 60000);   // breaker opens
    when(pool.all()).thenReturn(List.of(b));
    var m = new LbMetrics(reg, pool, mock(RequestLogBuffer.class));
    m.refresh();
    assertEquals(3, reg.get("lb.backend.inflight").tag("backend", "http://a").gauge().value());
    assertEquals(2, reg.get("lb.backend.circuit.state").tag("backend", "http://a").gauge().value());
    assertEquals(1, reg.get("lb.pool.backends").tag("state", "total").gauge().value());
  }
}
