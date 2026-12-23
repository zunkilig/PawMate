package com.hmdp.utils;

import cn.hutool.core.util.StrUtil;
import cn.hutool.json.*;
import java.time.LocalDateTime;
import java.util.concurrent.*;
import java.util.function.Function;
import javax.annotation.PreDestroy;
import org.redisson.api.*;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;

@Component
public class CacheClient {
  private final StringRedisTemplate redis;
  private final RedissonClient redisson;
  private final ExecutorService rebuild =
      new ThreadPoolExecutor(
          1,
          2,
          30,
          TimeUnit.SECONDS,
          new ArrayBlockingQueue<>(32),
          r -> {
            Thread t = new Thread(r, "hospital-cache-rebuild");
            t.setDaemon(true);
            return t;
          },
          new ThreadPoolExecutor.DiscardPolicy());

  public CacheClient(StringRedisTemplate r, RedissonClient l) {
    redis = r;
    redisson = l;
  }

  public void set(String key, Object value, Long time, TimeUnit unit) {
    redis
        .opsForValue()
        .set(
            key,
            JSONUtil.toJsonStr(value),
            unit.toSeconds(time) + ThreadLocalRandom.current().nextInt(30),
            TimeUnit.SECONDS);
  }

  public void setWithLogicalExpire(String key, Object value, Long time, TimeUnit unit) {
    RedisData d = new RedisData();
    d.setData(value);
    d.setExpireTime(LocalDateTime.now().plusSeconds(unit.toSeconds(time)));
    redis.opsForValue().set(key, JSONUtil.toJsonStr(d));
  }

  public <R, ID> R queryWithPassThrough(
      String prefix, ID id, Class<R> type, Function<ID, R> db, Long time, TimeUnit unit) {
    String key = prefix + id, json = redis.opsForValue().get(key);
    if (json != null) return StrUtil.isBlank(json) ? null : JSONUtil.toBean(json, type);
    R value = db.apply(id);
    if (value == null) redis.opsForValue().set(key, "", 2, TimeUnit.MINUTES);
    else set(key, value, time, unit);
    return value;
  }

  public <R, ID> R queryWithMutex(
      String prefix, ID id, Class<R> type, Function<ID, R> db, Long time, TimeUnit unit) {
    String key = prefix + id, json = redis.opsForValue().get(key);
    if (json != null) return StrUtil.isBlank(json) ? null : JSONUtil.toBean(json, type);
    RLock lock = redisson.getLock("petcare:cache-lock:" + key);
    boolean locked = false;
    try {
      locked = lock.tryLock(2, TimeUnit.SECONDS);
      if (!locked) throw new IllegalStateException("缓存重建繁忙");
      // 双重检查；Redisson watchdog 续期，只有持有者能解锁。
      return queryWithPassThrough(prefix, id, type, db, time, unit);
    } catch (InterruptedException e) {
      Thread.currentThread().interrupt();
      throw new IllegalStateException(e);
    } finally {
      if (locked && lock.isHeldByCurrentThread()) lock.unlock();
    }
  }

  public <R, ID> R queryWithLogicalExpire(
      String prefix, ID id, Class<R> type, Function<ID, R> db, Long time, TimeUnit unit) {
    String key = prefix + id, json = redis.opsForValue().get(key);
    if (StrUtil.isBlank(json)) {
      R v = db.apply(id);
      if (v != null) setWithLogicalExpire(key, v, time, unit);
      return v;
    }
    RedisData d = JSONUtil.toBean(json, RedisData.class);
    R old = d.getData() == null ? null : JSONUtil.toBean((JSONObject) d.getData(), type);
    if (d.getExpireTime().isBefore(LocalDateTime.now()))
      rebuild.submit(
          () -> {
            RLock lock = redisson.getLock("petcare:logical-lock:" + key);
            if (lock.tryLock())
              try {
                RedisData latest = JSONUtil.toBean(redis.opsForValue().get(key), RedisData.class);
                if (latest.getExpireTime().isBefore(LocalDateTime.now()))
                  setWithLogicalExpire(key, db.apply(id), time, unit);
              } finally {
                lock.unlock();
              }
          });
    return old;
  }

  @PreDestroy
  public void close() {
    rebuild.shutdownNow();
  }
}
