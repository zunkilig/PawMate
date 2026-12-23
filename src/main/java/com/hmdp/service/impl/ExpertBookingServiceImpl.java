package com.hmdp.service.impl;

import static com.hmdp.utils.AssertUtils.check;

import com.hmdp.dto.AppointmentFormDTO;
import com.hmdp.entity.*;
import com.hmdp.mapper.*;
import com.hmdp.service.*;
import com.hmdp.utils.*;
import java.time.*;
import java.util.*;
import javax.annotation.Resource;
import org.redisson.api.*;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.ClassPathResource;
import org.springframework.data.redis.connection.stream.*;
import org.springframework.data.redis.core.*;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

@Service
public class ExpertBookingServiceImpl implements IExpertBookingService {
  public static final String STREAM = "paw:expert:requests", GROUP = "paw-expert";
  private final String consumer = "expert-" + UUID.randomUUID();
  @Resource private StringRedisTemplate redis;
  @Resource private ScheduleMapper schedules;
  @Resource private AppointmentMapper appointments;
  @Resource private SlotEventMapper events;
  @Resource private IStaffRoleService roles;
  @Resource private PawAccess access;
  @Resource private RedisIdWorker ids;
  @Resource private RedissonClient locks;
  @Resource private IExpertBookingWriter writer;
  @Resource private TransactionTemplate tx;
  @Resource private INotificationService notices;
  @Resource private DoctorWatchMapper watches;

  @Value("${petcare.worker-enabled:true}")
  private boolean enabled;

  private String stock(long s) {
    return "paw:expert:stock:" + s;
  }

  private String holds(long s) {
    return "paw:expert:holds:" + s;
  }

  private String meta(long s) {
    return "paw:expert:batch:" + s;
  }

  private String statusKey(long id) {
    return "paw:expert:status:" + id;
  }

  public long request(long user, AppointmentFormDTO f) {
    check(
        f != null
            && f.getPetId() != null
            && f.getScheduleId() != null
            && f.getReason() != null
            && !f.getReason().isBlank()
            && f.getReason().length() <= 512,
        "请填写宠物、时段和就诊需求");
    access.pet(user, f.getPetId());
    Schedule s = schedules.selectById(f.getScheduleId());
    check(s != null && "EXPERT".equals(s.getBookingType()) && s.getClosedFlag() == 0, "请选择开放的专家排班");
    long id = ids.nextId("expert");
    DefaultRedisScript<Long> script = new DefaultRedisScript<>();
    script.setLocation(new ClassPathResource("expert-book.lua"));
    script.setResultType(Long.class);
    Long r =
        redis.execute(
            script,
            List.of(stock(s.getId()), holds(s.getId()), STREAM, statusKey(id), meta(s.getId())),
            String.valueOf(id),
            f.getPetId().toString(),
            String.valueOf(user),
            s.getId().toString(),
            f.getReason());
    check(
        r != null && r == 0,
        r != null && r == 2
            ? "该宠物已提交或已预约"
            : r != null && r == 3
                ? "尚未到放号时间"
                : r != null && r == 4
                    ? "批次未初始化或库存缺失，请联系管理员"
                    : r != null && r == 5 ? "放号已结束" : "名额已满或批次暂不可用");
    return id;
  }

  public void publish(long user, long id) {
    roles.requireAdmin(user);
    RLock lock = locks.getLock("paw:publish:" + id);
    lock.lock();
    try {
      Schedule s = schedules.selectById(id);
      check(
          s != null
              && "EXPERT".equals(s.getBookingType())
              && s.getClosedFlag() == 0
              && s.getReleaseTime() != null
              && s.getStartTime().isAfter(LocalDateTime.now()),
          "排班未配置为有效专家批次");
      String state = redis.opsForValue().get(stock(id));
      if (Boolean.TRUE.equals(redis.hasKey(meta(id)))) {
        check(state != null, "Redis库存缺失，必须人工核对后恢复");
        return;
      }
      check(!Integer.valueOf(1).equals(s.getPublishedFlag()), "已发布批次的Redis数据缺失，禁止重置库存");
      check(
          appointments.selectCount(
                      new com.baomidou.mybatisplus.core.conditions.query.QueryWrapper<Appointment>()
                          .eq("schedule_id", id))
                  == 0
              && !Boolean.TRUE.equals(redis.hasKey(holds(id))),
          "已有处理记录，禁止自动补库存");
      check(schedules.reservePublication(id) == 1, "排班已停诊或批次已被发布，请刷新");
      DefaultRedisScript<Long> publish =
          new DefaultRedisScript<>(
              "if redis.call('EXISTS',KEYS[1])==1 or redis.call('EXISTS',KEYS[2])==1 then return 0"
                  + " end;redis.call('SET',KEYS[1],ARGV[1]);redis.call('HSET',KEYS[2],'opens',ARGV[2],'closes',ARGV[3]);return"
                  + " 1",
              Long.class);
      redis.execute(
          publish,
          List.of(stock(id), meta(id)),
          s.getRemaining().toString(),
          String.valueOf(s.getReleaseTime().atZone(ZoneId.of("Asia/Shanghai")).toEpochSecond()),
          String.valueOf(s.getStartTime().atZone(ZoneId.of("Asia/Shanghai")).toEpochSecond()));
      for (DoctorWatch w :
          watches.selectList(
              new com.baomidou.mybatisplus.core.conditions.query.QueryWrapper<DoctorWatch>()
                  .eq("doctor_id", s.getDoctorId())))
        notices.send(
            w.getUserId(),
            "release:" + id + ":" + w.getUserId(),
            "关注医生已发布专家号",
            "放号时间 " + s.getReleaseTime() + "，请在门诊查看。");
    } finally {
      lock.unlock();
    }
  }

  public Map<String, Object> status(long user, long id) {
    Appointment a = appointments.selectById(id);
    if (a != null) {
      check(a.getUserId() == user, "申请不存在");
      return Map.of(
          "id", String.valueOf(id), "status", "CONFIRMED", "appointmentStatus", a.getStatus());
    }
    Map<Object, Object> r = redis.opsForHash().entries(statusKey(id));
    check(String.valueOf(user).equals(r.get("userId")), "申请不存在");
    Map<String, Object> safe = new HashMap<>();
    safe.put("status", r.get("status"));
    if (r.containsKey("reason")) safe.put("reason", r.get("reason"));
    return safe;
  }

  private byte[] b(String s) {
    return s.getBytes(java.nio.charset.StandardCharsets.UTF_8);
  }

  public void drainOnce() {
    try {
      redis.execute(
          (RedisCallback<Object>)
              c -> c.execute("XGROUP", b("CREATE"), b(STREAM), b(GROUP), b("0"), b("MKSTREAM")));
    } catch (Exception e) {
      if (!e.toString().contains("BUSYGROUP")) throw e;
    }
    redis.execute(
        (RedisCallback<Object>)
            c ->
                c.execute(
                    "XAUTOCLAIM",
                    b(STREAM),
                    b(GROUP),
                    b(consumer),
                    b("30000"),
                    b("0-0"),
                    b("COUNT"),
                    b("30")));
    consume(
        redis
            .opsForStream()
            .read(
                Consumer.from(GROUP, consumer),
                StreamReadOptions.empty().count(30),
                StreamOffset.create(STREAM, ReadOffset.from("0"))));
    consume(
        redis
            .opsForStream()
            .read(
                Consumer.from(GROUP, consumer),
                StreamReadOptions.empty().count(30),
                StreamOffset.create(STREAM, ReadOffset.lastConsumed())));
  }

  private void consume(List<MapRecord<String, Object, Object>> batch) {
    if (batch == null) return;
    for (var msg : batch) {
      var v = msg.getValue();
      long id = Long.parseLong(v.get("id").toString()),
          pet = Long.parseLong(v.get("petId").toString()),
          user = Long.parseLong(v.get("userId").toString()),
          schedule = Long.parseLong(v.get("scheduleId").toString());
      RLock lock = locks.getLock("paw:expert:request-lock:" + id);
      if (!lock.tryLock()) continue;
      try {
        if (!"FAILED".equals(redis.opsForHash().get(statusKey(id), "status"))) {
          try {
            writer.persist(id, user, pet, schedule, v.get("reason").toString());
            redis.opsForHash().put(statusKey(id), "status", "CONFIRMED");
          } catch (IllegalArgumentException e) {
            if (appointments.selectById(id) != null) continue;
            redis.execute(
                new DefaultRedisScript<>(
                    "if redis.call('HGET',KEYS[1],ARGV[1])==ARGV[2] then if"
                        + " redis.call('EXISTS',KEYS[2])==0 then return -1"
                        + " end;redis.call('HDEL',KEYS[1],ARGV[1]);redis.call('INCR',KEYS[2]);end;redis.call('HSET',KEYS[3],'status','FAILED','reason',ARGV[3]);return"
                        + " 1",
                    Long.class),
                List.of(holds(schedule), stock(schedule), statusKey(id)),
                String.valueOf(pet),
                String.valueOf(id),
                e.getMessage());
            if (!"FAILED".equals(redis.opsForHash().get(statusKey(id), "status"))) continue;
          }
        }
        redis.opsForStream().acknowledge(STREAM, GROUP, msg.getId());
      } finally {
        lock.unlock();
      }
    }
  }

  public void returnSlots() {
    for (SlotEvent e :
        events.selectList(
            new com.baomidou.mybatisplus.core.conditions.query.QueryWrapper<SlotEvent>()
                .eq("processed", 0)
                .last("LIMIT 100"))) {
      Long r =
          redis.execute(
              new DefaultRedisScript<>(
                  "if redis.call('SISMEMBER',KEYS[3],ARGV[3])==1 then return 1 end;if"
                      + " redis.call('EXISTS',KEYS[1])==0 or redis.call('EXISTS',KEYS[4])==0 then"
                      + " return -1 end;if redis.call('HGET',KEYS[2],ARGV[1])==ARGV[2] then"
                      + " redis.call('HDEL',KEYS[2],ARGV[1]);local"
                      + " closes=tonumber(redis.call('HGET',KEYS[4],'closes') or '0');if"
                      + " tonumber(redis.call('TIME')[1])<closes then"
                      + " redis.call('INCR',KEYS[1]);end;end;redis.call('SADD',KEYS[3],ARGV[3]);return"
                      + " 1",
                  Long.class),
              List.of(
                  stock(e.getScheduleId()),
                  holds(e.getScheduleId()),
                  "paw:expert:returned",
                  meta(e.getScheduleId())),
              e.getPetId().toString(),
              e.getAppointmentId().toString(),
              e.getId().toString());
      if (Long.valueOf(1).equals(r)) {
        e.setProcessed(1);
        events.updateById(e);
      }
    }
  }

  public Map<String, Object> reconcile(long user, long id) {
    roles.requireAdmin(user);
    Schedule s = schedules.selectById(id);
    check(s != null, "排班不存在");
    Map<String, Object> out = new LinkedHashMap<>();
    out.put("schedule", s);
    out.put("redisRemaining", redis.opsForValue().get(stock(id)));
    out.put("heldPets", redis.opsForHash().size(holds(id)));
    out.put(
        "activeAppointments",
        appointments.selectCount(
            new com.baomidou.mybatisplus.core.conditions.query.QueryWrapper<Appointment>()
                .eq("schedule_id", id)
                .eq("active_flag", 1)));
    out.put(
        "unprocessedReturns",
        events.selectCount(
            new com.baomidou.mybatisplus.core.conditions.query.QueryWrapper<SlotEvent>()
                .eq("schedule_id", id)
                .eq("processed", 0)));
    return out;
  }

  public void close(long user, long id) {
    roles.requireAdmin(user);
    tx.executeWithoutResult(
        t -> {
          Schedule s = schedules.selectForUpdate(id);
          check(s != null, "排班不存在");
          s.setClosedFlag(1);
          schedules.updateById(s);
          for (Appointment a :
              appointments.selectList(
                  new com.baomidou.mybatisplus.core.conditions.query.QueryWrapper<Appointment>()
                      .eq("schedule_id", id)
                      .eq("status", "BOOKED"))) {
            a = appointments.selectForUpdate(a.getId());
            if (!"BOOKED".equals(a.getStatus())) continue;
            appointments.cancelOwned(a.getId());
            schedules.restoreStock(id);
            if ("EXPERT".equals(s.getBookingType()))
              events.insert(
                  new SlotEvent()
                      .setAppointmentId(a.getId())
                      .setScheduleId(id)
                      .setPetId(a.getPetId())
                      .setProcessed(0));
            notices.send(a.getUserId(), "closed:" + a.getId(), "预约因停诊取消", "医生排班已关闭，请重新选择时段。");
          }
        });
    if (Boolean.TRUE.equals(redis.hasKey(meta(id))))
      redis.opsForHash().put(meta(id), "closes", "0");
  }

  @Scheduled(fixedDelay = 1000, initialDelay = 5000)
  public void poll() {
    if (enabled)
      try {
        drainOnce();
        returnSlots();
      } catch (Exception e) {
        org.slf4j.LoggerFactory.getLogger(getClass()).warn("专家预约保留待重试: {}", e.toString());
      }
  }
}
