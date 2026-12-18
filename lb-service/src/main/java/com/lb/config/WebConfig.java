package com.lb.config;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.config.annotation.*;
@Configuration
public class WebConfig implements WebMvcConfigurer {
  private final LbProperties props;
  public WebConfig(LbProperties props){ this.props = props; }
  @Override public void addCorsMappings(CorsRegistry r){
    r.addMapping("/api/**").allowedOrigins(props.admin().corsOrigin()).allowedMethods("GET","POST","PUT","DELETE");
  }
}
