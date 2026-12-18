package com.lb.admin;
import com.lb.config.LbProperties;
import com.lb.pool.PoolManager;
import com.lb.repo.ServerRepo;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.stereotype.Component;
/** Adds any configured seed servers that are not yet registered, then builds the in-memory pool. */
@Component
public class Seeder implements ApplicationRunner {
  private final ServerRepo repo; private final PoolManager pool; private final LbProperties props; private final UrlValidator validator;
  Seeder(ServerRepo r, PoolManager p, LbProperties pr, UrlValidator v){ repo = r; pool = p; props = pr; validator = v; }
  public void run(ApplicationArguments args){
    for (String u : props.admin().seedServers()) {
      if (u.isBlank()) continue;
      String url = validator.normalize(u);
      if (!repo.existsByUrl(url)) pool.add(url);
    }
    pool.reload();
  }
}
