package com.hmdp.config;

import com.hmdp.utils.*;
import javax.annotation.Resource;
import org.springframework.context.annotation.Configuration;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.web.servlet.config.annotation.*;

@Configuration
public class MvcConfig implements WebMvcConfigurer {
  @Resource private StringRedisTemplate stringRedisTemplate;

  public void addInterceptors(InterceptorRegistry r) {
    r.addInterceptor(new RefreshTokenInterceptor(stringRedisTemplate))
        .addPathPatterns("/**")
        .order(0);
    r.addInterceptor(new LoginInterceptor())
        .excludePathPatterns(
            "/",
            "/index.html",
            "/app.js",
            "/styles.css",
            "/assets/**",
            "/uploads/**",
            "/pawmate.js",
            "/pawmate.css",
            "/error",
            "/health",
            "/user/code",
            "/user/login")
        .order(1);
  }
}
