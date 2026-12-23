package com.hmdp.service.impl;

import cn.hutool.core.bean.BeanUtil;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.hmdp.dto.Result;
import com.hmdp.entity.*;
import com.hmdp.mapper.VoucherOrderMapper;
import com.hmdp.service.*;
import com.hmdp.utils.*;
import java.nio.charset.StandardCharsets;
import java.time.*;
import java.util.*;
import javax.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.redisson.api.*;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.ClassPathResource;
import org.springframework.data.redis.connection.stream.*;
import org.springframework.data.redis.core.*;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;

@Slf4j
@Service
public class VoucherOrderServiceImpl extends ServiceImpl<VoucherOrderMapper, VoucherOrder>
    implements IVoucherOrderService {
  public static final String STREAM = "petcare:stream.orders", GROUP = "petcare-orders";
  @Resource private ISeckillVoucherService seckillVoucherService;
  @Resource private RedisIdWorker redisIdWorker;
  @Resource private RedissonClient redissonClient;
  @Resource private StringRedisTemplate stringRedisTemplate;
  @Resource private ICouponOrderWriter writer;

  @Value("${petcare.worker-enabled:true}")
  private boolean enabled;

  private boolean groupReady;
  private final String consumer = "worker-" + UUID.randomUUID();
  private static final DefaultRedisScript<Long> SCRIPT = new DefaultRedisScript<>();

  static {
    SCRIPT.setLocation(new ClassPathResource("seckill.lua"));
    SCRIPT.setResultType(Long.class);
  }

  public void ensureGroup() {

    try {
      stringRedisTemplate.execute(
          (RedisCallback<Object>)
              c ->
                  c.execute(
                      "XGROUP",
                      bytes("CREATE"),
                      bytes(STREAM),
                      bytes(GROUP),
                      bytes("0"),
                      bytes("MKSTREAM")));
    } catch (Exception e) {
      if (!messages(e).contains("BUSYGROUP")) throw e;
    }
    groupReady = true;
  }

  private byte[] bytes(String v) {
    return v.getBytes(StandardCharsets.UTF_8);
  }

  private String messages(Throwable e) {
    StringBuilder s = new StringBuilder();
    while (e != null) {
      s.append(e.getMessage());
      e = e.getCause();
    }
    return s.toString();
  }

  @Override
  public Result seckillVoucher(Long voucherId) {
    SeckillVoucher v = seckillVoucherService.getById(voucherId);
    if (v == null) return Result.fail("体验券不存在");
    LocalDateTime now = LocalDateTime.now();
    if (now.isBefore(v.getBeginTime())) return Result.fail("领取尚未开始");
    if (now.isAfter(v.getEndTime())) return Result.fail("领取已结束");
    Long user = UserHolder.getUser().getId();
    if (query().eq("user_id", user).eq("voucher_id", voucherId).count() > 0)
      return Result.fail("每人限领一次");
    long id = redisIdWorker.nextId("coupon-order");
    Long r =
        stringRedisTemplate.execute(
            SCRIPT,
            Arrays.asList(
                "petcare:seckill:stock:" + voucherId,
                "petcare:seckill:order:" + voucherId,
                STREAM,
                "petcare:order:status:" + id),
            voucherId.toString(),
            user.toString(),
            String.valueOf(id));
    if (r == null || r != 0) return Result.fail(r != null && r == 2 ? "每人限领一次" : "券已领完或库存尚未初始化");
    // 受理成功不等于落库成功，前端通过 /coupon-orders/{id}/status 查询。
    return Result.ok(String.valueOf(id));
  }

  @Scheduled(fixedDelay = 1000, initialDelay = 3000)
  public void poll() {
    if (!enabled) return;
    try {
      drainOnce();
    } catch (Exception e) {
      log.warn("券订单暂未处理，保留消息待重试: {}", e.toString());
    }
  }

  public void drainOnce() {
    ensureGroup();
    // Redis 6.2+：接管停机消费者超过30秒的 pending，进程重启也不会漏消息。
    Object raw =
        stringRedisTemplate.execute(
            (RedisCallback<Object>)
                c ->
                    c.execute(
                        "XAUTOCLAIM",
                        bytes(STREAM),
                        bytes(GROUP),
                        bytes(consumer),
                        bytes("30000"),
                        bytes("0-0"),
                        bytes("COUNT"),
                        bytes("20")));
    // claim 后按当前消费者 pending 列表读取，随后读取新消息。
    consume(
        stringRedisTemplate
            .opsForStream()
            .read(
                Consumer.from(GROUP, consumer),
                StreamReadOptions.empty().count(20),
                StreamOffset.create(STREAM, ReadOffset.from("0"))));
    consume(
        stringRedisTemplate
            .opsForStream()
            .read(
                Consumer.from(GROUP, consumer),
                StreamReadOptions.empty().count(20),
                StreamOffset.create(STREAM, ReadOffset.lastConsumed())));
  }

  private void consume(List<MapRecord<String, Object, Object>> batch) {
    if (batch == null) return;
    for (var record : batch) {
      VoucherOrder order = BeanUtil.fillBeanWithMap(record.getValue(), new VoucherOrder(), true);
      RLock lock =
          redissonClient.getLock(
              "petcare:lock:order:" + order.getUserId() + ":" + order.getVoucherId());
      if (!lock.tryLock()) continue; // 不确认消息，下次继续。
      try {
        if ("FAILED"
            .equals(
                stringRedisTemplate
                    .opsForHash()
                    .get("petcare:order:status:" + order.getId(), "status"))) {
          stringRedisTemplate.opsForStream().acknowledge(STREAM, GROUP, record.getId());
          continue;
        }
        writer.persist(order); // 独立 Spring Bean，事务提交后才确认。
        stringRedisTemplate
            .opsForHash()
            .put("petcare:order:status:" + order.getId(), "status", "CONFIRMED");
        stringRedisTemplate.opsForStream().acknowledge(STREAM, GROUP, record.getId());
      } catch (IllegalArgumentException e) {
        stringRedisTemplate.execute(
            new DefaultRedisScript<>(
                "if redis.call('HGET',KEYS[3],'status')=='PENDING' then"
                    + " redis.call('SREM',KEYS[2],ARGV[1]); redis.call('INCR',KEYS[1]);"
                    + " redis.call('HSET',KEYS[3],'status','FAILED','reason',ARGV[2]); end; return"
                    + " 1",
                Long.class),
            Arrays.asList(
                "petcare:seckill:stock:" + order.getVoucherId(),
                "petcare:seckill:order:" + order.getVoucherId(),
                "petcare:order:status:" + order.getId()),
            order.getUserId().toString(),
            e.getMessage());
        stringRedisTemplate.opsForStream().acknowledge(STREAM, GROUP, record.getId());
      } finally {
        lock.unlock();
      }
    }
  }

  @Override
  public Result queryMyOrders() {
    return Result.ok(
        query().eq("user_id", UserHolder.getUser().getId()).orderByDesc("create_time").list());
  }

  @Override
  public Result queryOrderStatus(Long orderId) {
    VoucherOrder order = getById(orderId);
    Long userId = UserHolder.getUser().getId();
    if (order != null && order.getUserId().equals(userId))
      return Result.ok(Map.of("id", orderId.toString(), "status", "CONFIRMED"));
    Map<Object, Object> status =
        stringRedisTemplate.opsForHash().entries("petcare:order:status:" + orderId);
    if (!userId.toString().equals(status.get("userId"))) return Result.fail("订单不存在");
    return Result.ok(status);
  }
}
