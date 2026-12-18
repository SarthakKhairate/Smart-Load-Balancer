package com.lb.proxy;
import com.lb.config.LbProperties;
import com.lb.model.RequestLog;
import com.lb.repo.LogRepo;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicLong;
import org.slf4j.*;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/** Bounded queue + batch writer: logging never blocks traffic; when full, entries are dropped and counted. */
@Component
public class RequestLogBuffer {
  private static final Logger log = LoggerFactory.getLogger(RequestLogBuffer.class);
  private final BlockingQueue<RequestLog> queue;
  private final AtomicLong dropped = new AtomicLong();
  private final LogRepo repo; private final int retentionDays;

  public RequestLogBuffer(LogRepo repo, LbProperties props){
    this.repo = repo; this.queue = new ArrayBlockingQueue<>(props.logs().queueSize()); this.retentionDays = props.logs().retentionDays();
  }
  public void offer(RequestLog l){ if (!queue.offer(l)) dropped.incrementAndGet(); }
  public long dropped(){ return dropped.get(); }

  @Scheduled(fixedDelay = 1000)
  public void flush(){
    List<RequestLog> batch = new ArrayList<>(500);
    queue.drainTo(batch, 500);
    if (!batch.isEmpty()) try { repo.saveAll(batch); } catch (Exception e) { log.warn("Log flush failed: {}", e.getMessage()); }
  }
  @Scheduled(cron = "0 0 * * * *")
  public void purge(){
    int n = repo.deleteOlderThan(Instant.now().minus(retentionDays, ChronoUnit.DAYS));
    if (n > 0) log.info("Purged {} old request logs", n);
  }
}
