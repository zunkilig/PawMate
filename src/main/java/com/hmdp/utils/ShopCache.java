package com.hmdp.utils;

import com.github.benmanes.caffeine.cache.*;
import com.hmdp.entity.Shop;
import com.hmdp.mapper.ShopMapper;
import java.util.concurrent.TimeUnit;
import javax.annotation.Resource;
import org.redisson.api.*;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

@Component
public class ShopCache {
  @Resource private ShopMapper shops;
  @Resource private RedissonClient redisson;
  @Resource private CacheClient cache;
  @Resource private org.springframework.data.redis.core.StringRedisTemplate redis;

  @Value("${paw.cache.local:false}")
  private boolean local;

  @Value("${paw.cache.bloom:false}")
  private boolean bloom;

  private volatile boolean ready = false;
  private final Cache<Long, String> l1 =
      Caffeine.newBuilder()
          .maximumSize(256)
          .expireAfterWrite(5, TimeUnit.SECONDS)
          .recordStats()
          .build();

  @EventListener(ApplicationReadyEvent.class)
  public void warm() {
    if (bloom) {
      RBloomFilter<Long> f = redisson.getBloomFilter("paw:bloom:shops:v1");
      f.tryInit(100000, 0.01);
      for (Shop s : shops.selectList(null)) f.add(s.getId());
      ready = true;
    }
  }

  public void newId(Long id) {
    if (bloom && id != null) redisson.<Long>getBloomFilter("paw:bloom:shops:v1").add(id);
  }

  public Shop get(long id) {
    if (bloom && ready) {
      RBloomFilter<Long> filter = redisson.getBloomFilter("paw:bloom:shops:v1");
      if (!Boolean.TRUE.equals(redis.hasKey("paw:bloom:shops:v1")) || !filter.isExists())
        ready = false;
      else if (!filter.contains(id)) return null;
    }
    String hit = local ? l1.getIfPresent(id) : null;
    if (hit != null) return cn.hutool.json.JSONUtil.toBean(hit, Shop.class);
    Shop value =
        cache.queryWithMutex(
            RedisConstants.CACHE_SHOP_KEY,
            id,
            Shop.class,
            shops::selectById,
            RedisConstants.CACHE_SHOP_TTL,
            TimeUnit.MINUTES);
    if (local && value != null) l1.put(id, cn.hutool.json.JSONUtil.toJsonStr(value));
    return value;
  }

  public void invalidate(long id) {
    l1.invalidate(id);
  }

  public String metrics() {
    return l1.stats().toString();
  }
}
