package com.hmdp.config;

import org.redisson.Redisson;
import org.redisson.api.RedissonClient;
import org.redisson.config.Config;
import org.springframework.boot.autoconfigure.data.redis.RedisProperties;
import org.springframework.context.annotation.*;
import org.springframework.util.StringUtils;

@Configuration
public class RedissonConfig {
  @Bean(destroyMethod = "shutdown")
  public RedissonClient redissonClient(RedisProperties redis) {
    Config c = new Config();
    c.setThreads(4).setNettyThreads(4);
    var s =
        c.useSingleServer()
            .setAddress("redis://" + redis.getHost() + ":" + redis.getPort())
            .setDatabase(redis.getDatabase())
            .setConnectionMinimumIdleSize(1)
            .setConnectionPoolSize(8);
    if (StringUtils.hasText(redis.getPassword())) s.setPassword(redis.getPassword());
    return Redisson.create(c);
  }
}
