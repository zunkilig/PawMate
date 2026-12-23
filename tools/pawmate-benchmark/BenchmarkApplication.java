package benchmark;

import com.hmdp.HmDianPingApplication;
import com.hmdp.entity.Shop;
import com.hmdp.mapper.ShopMapper;
import com.hmdp.service.IExpertBookingService;
import com.hmdp.utils.ShopCache;
import java.time.LocalDateTime;
import java.util.*;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicLong;
import java.util.concurrent.atomic.AtomicBoolean;
import org.apache.ibatis.executor.Executor;
import org.apache.ibatis.mapping.MappedStatement;
import org.apache.ibatis.plugin.Interceptor;
import org.apache.ibatis.plugin.Intercepts;
import org.apache.ibatis.plugin.Invocation;
import org.apache.ibatis.plugin.Signature;
import org.apache.ibatis.session.ResultHandler;
import org.apache.ibatis.session.RowBounds;
import org.springframework.boot.SpringApplication;
import org.aopalliance.intercept.MethodInterceptor;
import org.springframework.aop.framework.ProxyFactory;
import org.springframework.beans.factory.config.BeanPostProcessor;
import org.springframework.context.annotation.*;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.context.request.*;

import static com.hmdp.utils.RedisConstants.CACHE_SHOP_KEY;
import static com.hmdp.utils.RedisConstants.LOGIN_USER_KEY;

// Compiled separately from the production application and run against disposable services.
@Configuration
public class BenchmarkApplication {
  private static final AtomicBoolean failDetailDelete = new AtomicBoolean();
  private static final AtomicLong failedDeletes = new AtomicLong();

  @Bean
  static BeanPostProcessor detailDeleteFailure() {
    return new BeanPostProcessor() {
      @Override
      public Object postProcessAfterInitialization(Object bean, String name) {
        if (!name.equals("stringRedisTemplate")) return bean;
        var proxy = new ProxyFactory(bean);
        proxy.setProxyTargetClass(true);
        proxy.addAdvice((MethodInterceptor) call -> {
          if (call.getMethod().getName().equals("delete")
              && call.getArguments().length == 1
              && (CACHE_SHOP_KEY + "1").equals(call.getArguments()[0])
              && failDetailDelete.get()) {
            failedDeletes.incrementAndGet();
            throw new IllegalStateException("Benchmark injected cache delete failure");
          }
          return call.proceed();
        });
        return proxy.getProxy();
      }
    };
  }

  public static void main(String[] args) {
    new SpringApplication(HmDianPingApplication.class, BenchmarkApplication.class).run(args);
    System.out.println("PawMate benchmark ready");
  }

  @Bean("profileCache")
  @Primary
  ShopCache benchmarkShopCache(ShopMapper shops) {
    return new ShopCache() {
      @Override
      public Shop get(long id) {
        var request = (ServletRequestAttributes) RequestContextHolder.currentRequestAttributes();
        if ("sql".equals(request.getRequest().getHeader("X-Benchmark-Source"))) {
          return shops.selectById(id);
        }
        return super.get(id);
      }
    };
  }

  @Bean
  DetailQueryCounter detailQueryCounter() {
    return new DetailQueryCounter();
  }

  @Intercepts(@Signature(type = Executor.class, method = "query",
      args = {MappedStatement.class, Object.class, RowBounds.class, ResultHandler.class}))
  public static class DetailQueryCounter implements Interceptor {
    private final AtomicLong reads = new AtomicLong();

    @Override
    public Object intercept(Invocation call) throws Throwable {
      var statement = (MappedStatement) call.getArgs()[0];
      if (statement.getId().equals(ShopMapper.class.getName() + ".selectById")) {
        reads.incrementAndGet();
      }
      return call.proceed();
    }
  }

  @RestController
  @RequestMapping("/benchmark")
  public static class FixtureController {
    private static final int FIRST_ID = 10000;
    private final JdbcTemplate db;
    private final StringRedisTemplate redis;
    private final IExpertBookingService expert;
    private final DetailQueryCounter detailReads;

    FixtureController(JdbcTemplate db, StringRedisTemplate redis, IExpertBookingService expert,
        DetailQueryCounter detailReads) {
      this.db = db;
      this.redis = redis;
      this.expert = expert;
      this.detailReads = detailReads;
    }

    @PostMapping("/fixtures")
    public Map<String, Object> fixtures() {
      List<Object[]> users = new ArrayList<>();
      List<Object[]> pets = new ArrayList<>();
      for (int i = 0; i < 1000; i++) {
        long id = FIRST_ID + i;
        users.add(new Object[]{id, "benchmark-" + id, "测试用户" + i});
        pets.add(new Object[]{id, id, "测试宠物" + i, "CAT"});
      }
      db.batchUpdate("INSERT INTO tb_user(id,phone,nick_name) VALUES(?,?,?)", users);
      db.batchUpdate("INSERT INTO tb_pet(id,owner_id,name,species) VALUES(?,?,?,?)", pets);
      List<String> tokens = new ArrayList<>();
      for (int i = 0; i < users.size(); i++) {
        String token = UUID.randomUUID().toString();
        String key = LOGIN_USER_KEY + token;
        redis.opsForHash().putAll(key, Map.of("id", String.valueOf(FIRST_ID + i), "nickName", "测量账号"));
        redis.expire(key, 30, TimeUnit.MINUTES);
        tokens.add(token);
      }
      return Map.of("firstId", FIRST_ID, "tokens", tokens);
    }

    @GetMapping("/shop-reads")
    public long shopReads() {
      return detailReads.reads.get();
    }

    @PostMapping("/cache-delete-failure")
    public void setDeleteFailure(@RequestParam boolean enabled) {
      failDetailDelete.set(enabled);
    }

    @GetMapping("/cache-state/{id}")
    public Map<String, Object> cacheState(@PathVariable long id) {
      String cached = redis.opsForValue().get(CACHE_SHOP_KEY + id);
      return Map.of(
          "databaseOpenHours", db.queryForObject(
              "SELECT open_hours FROM tb_shop WHERE id=?", String.class, id),
          "cachedJson", cached == null ? "" : cached,
          "pendingRepairs", db.queryForObject(
              "SELECT COUNT(*) FROM tb_cache_event WHERE shop_id=? AND processed=0", Long.class, id),
          "failedDeletes", failedDeletes.get());
    }

    @DeleteMapping("/cache/{id}")
    public void deleteCache(@PathVariable long id) {
      redis.delete(CACHE_SHOP_KEY + id);
    }

    @PostMapping("/schedule")
    public long publish(@RequestParam int capacity, @RequestParam int round) {
      var now = LocalDateTime.now();
      var start = now.plusDays(1).withHour(19).withMinute(round).withSecond(0).withNano(0);
      db.update("INSERT INTO tb_schedule(doctor_id,start_time,end_time,capacity,remaining,"
              + "booking_type,release_time) VALUES(1,?,?,?,?,'EXPERT',?)",
          start, start.plusMinutes(45), capacity, capacity, now.minusMinutes(1));
      long id = db.queryForObject("SELECT id FROM tb_schedule WHERE doctor_id=1 AND start_time=?",
          Long.class, start);
      expert.publish(1, id);
      return id;
    }

    @GetMapping("/schedule/{id}")
    public Map<String, Object> audit(@PathVariable long id) {
      var counts = db.queryForMap("SELECT COUNT(*) AS booked, COUNT(DISTINCT pet_id) AS distinct_pets "
          + "FROM tb_appointment WHERE schedule_id=? AND status='BOOKED' AND active_flag=1", id);
      long dbRemaining = db.queryForObject("SELECT remaining FROM tb_schedule WHERE id=?", Long.class, id);
      String redisRemaining = redis.opsForValue().get("paw:expert:stock:" + id);
      long held = redis.opsForHash().size("paw:expert:holds:" + id);
      long pending = redis.opsForStream().pending("paw:expert:requests", "paw-expert").getTotalPendingMessages();
      long totalStreamMessages = redis.opsForStream().size("paw:expert:requests");
      return Map.of("booked", counts.get("booked"), "distinctPets", counts.get("distinct_pets"),
          "dbRemaining", dbRemaining, "redisRemaining", Long.parseLong(redisRemaining),
          "held", held, "pending", pending, "streamLength", totalStreamMessages);
    }
  }
}
