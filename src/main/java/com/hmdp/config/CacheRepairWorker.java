package com.hmdp.config;

import com.hmdp.entity.*;
import com.hmdp.mapper.*;
import com.hmdp.service.*;
import com.hmdp.utils.*;
import javax.annotation.Resource;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
public class CacheRepairWorker {
  @Resource private CacheEventMapper events;
  @Resource private ShopMapper shops;
  @Resource private ShopCache cache;
  @Resource private IPlaceService places;
  @Resource private StringRedisTemplate redis;

  @org.springframework.beans.factory.annotation.Value("${petcare.worker-enabled:true}")
  private boolean enabled;

  @Scheduled(fixedDelay = 3000, initialDelay = 5000)
  public void poll() {
    if (!enabled) return;
    try {
      for (CacheEvent e :
          events.selectList(
              new com.baomidou.mybatisplus.core.conditions.query.QueryWrapper<CacheEvent>()
                  .eq("processed", 0)
                  .last("LIMIT 100"))) {
        Shop s = shops.selectById(e.getShopId());
        cache.newId(e.getShopId());
        cache.invalidate(e.getShopId());
        redis.delete(RedisConstants.CACHE_SHOP_KEY + e.getShopId());
        if (s != null) {
          for (String k : java.util.List.of("HOSPITAL", "GROOMING", "PARK", "BOARDING", "CAFE"))
            redis.opsForGeo().remove("paw:geo:" + k, s.getId().toString());
          for (int t = 1; t <= 3; t++)
            redis.opsForGeo().remove(RedisConstants.SHOP_GEO_KEY + t, s.getId().toString());
          places.index(null, s);
        }
        e.setProcessed(1);
        events.updateById(e);
      }
    } catch (Exception e) {
      org.slf4j.LoggerFactory.getLogger(getClass()).warn("缓存修复待重试: {}", e.toString());
    }
  }
}
