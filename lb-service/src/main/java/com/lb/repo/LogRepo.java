package com.lb.repo;
import com.lb.model.RequestLog;
import java.time.Instant;
import java.util.List;
import org.springframework.data.jpa.repository.*;
import org.springframework.data.repository.query.Param;
import org.springframework.transaction.annotation.Transactional;
public interface LogRepo extends JpaRepository<RequestLog, Long> {
  List<RequestLog> findTop50ByOrderByIdDesc();
  @Transactional @Modifying @Query("delete from RequestLog r where r.createdAt < :cutoff")
  int deleteOlderThan(@Param("cutoff") Instant cutoff);
}
