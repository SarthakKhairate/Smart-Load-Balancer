package com.lb.repo;
import com.lb.model.BackendServer;
import org.springframework.data.jpa.repository.JpaRepository;
public interface ServerRepo extends JpaRepository<BackendServer, Long> { boolean existsByUrl(String url); }
