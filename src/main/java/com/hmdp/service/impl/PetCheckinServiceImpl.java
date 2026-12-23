package com.hmdp.service.impl;

import static com.hmdp.utils.AssertUtils.check;

import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.hmdp.entity.*;
import com.hmdp.mapper.*;
import com.hmdp.service.*;
import com.hmdp.utils.*;
import java.time.*;
import java.util.*;
import javax.annotation.Resource;
import org.springframework.stereotype.Service;

@Service
public class PetCheckinServiceImpl extends ServiceImpl<PetCheckinMapper, PetCheckin>
    implements IPetCheckinService {
  @Resource private PawAccess access;
  @Resource private org.springframework.data.redis.core.StringRedisTemplate redis;

  private void kind(String k) {
    check(Set.of("FEED", "WALK", "GROOM").contains(k), "打卡类型无效");
  }

  public Map<String, Object> mark(long user, long pet, String k) {
    access.pet(user, pet);
    kind(k);
    LocalDate day = LocalDate.now(ZoneId.of("Asia/Shanghai"));
    try {
      save(new PetCheckin().setPetId(pet).setKind(k).setCheckDay(day));
    } catch (org.springframework.dao.DuplicateKeyException ignored) {
    }
    return calendar(user, pet, k, day.toString().substring(0, 7));
  }

  public Map<String, Object> calendar(long user, long pet, String k, String month) {
    access.pet(user, pet);
    kind(k);
    YearMonth m;
    try {
      m = YearMonth.parse(month);
    } catch (Exception e) {
      throw new IllegalArgumentException("月份格式应为yyyy-MM");
    }
    check(m.getYear() >= 2020 && m.getYear() <= 2100, "月份超出范围");
    String key = "paw:checkin:" + pet + ":" + k + ":" + m.toString().replace("-", "");
    // 数据库保存打卡事实，Redis丢失后可以重建。位更新是幂等的。
    List<Integer> days = new ArrayList<>();
    for (PetCheckin c :
        query()
            .eq("pet_id", pet)
            .eq("kind", k)
            .ge("check_day", m.atDay(1))
            .le("check_day", m.atEndOfMonth())
            .list()) {
      int d = c.getCheckDay().getDayOfMonth();
      days.add(d);
      redis.opsForValue().setBit(key, d - 1, true);
    }
    redis.expire(key, 400, java.util.concurrent.TimeUnit.DAYS);
    LocalDate now = LocalDate.now(ZoneId.of("Asia/Shanghai"));
    int streak = 0;
    if (YearMonth.from(now).equals(m)) {
      List<Long> bits =
          redis
              .opsForValue()
              .bitField(
                  key,
                  org.springframework.data.redis.connection.BitFieldSubCommands.create()
                      .get(
                          org.springframework.data.redis.connection.BitFieldSubCommands.BitFieldType
                              .unsigned(now.getDayOfMonth()))
                      .valueAt(0));
      long v = bits == null || bits.isEmpty() || bits.get(0) == null ? 0 : bits.get(0);
      while ((v & 1) == 1) {
        streak++;
        v >>>= 1;
      }
    }
    Long total =
        redis.execute(
            (org.springframework.data.redis.core.RedisCallback<Long>)
                c ->
                    c.stringCommands()
                        .bitCount(key.getBytes(java.nio.charset.StandardCharsets.UTF_8)));
    return Map.of(
        "days",
        days,
        "total",
        total == null ? 0 : total,
        "streak",
        streak,
        "month",
        month,
        "kind",
        k);
  }
}
