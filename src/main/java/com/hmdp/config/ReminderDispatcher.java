package com.hmdp.config;

import com.hmdp.entity.Reminder;
import com.hmdp.service.*;
import java.time.*;
import java.util.*;
import javax.annotation.Resource;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
public class ReminderDispatcher {
  @Resource private IReminderService reminders;
  @Resource private StringRedisTemplate redis;

  @Value("${petcare.worker-enabled:true}")
  private boolean enabled;

  @Scheduled(fixedDelay = 5000, initialDelay = 10000)
  public void poll() {
    if (!enabled) return;
    try {
      for (Reminder r :
          reminders.query().eq("status", "WAITING").orderByAsc("due_time").last("LIMIT 200").list())
        redis
            .opsForZSet()
            .add(
                "paw:reminders",
                r.getId().toString(),
                r.getDueTime().atZone(ZoneId.of("Asia/Shanghai")).toInstant().toEpochMilli());
      Set<String> due =
          redis.opsForZSet().rangeByScore("paw:reminders", 0, System.currentTimeMillis(), 0, 100);
      if (due != null)
        for (String id : due) {
          reminders.deliver(Long.parseLong(id));
          Reminder current = reminders.getById(Long.valueOf(id));
          if (current == null || !"WAITING".equals(current.getStatus()))
            redis.opsForZSet().remove("paw:reminders", id);
          else
            redis
                .opsForZSet()
                .add(
                    "paw:reminders",
                    id,
                    current
                        .getDueTime()
                        .atZone(ZoneId.of("Asia/Shanghai"))
                        .toInstant()
                        .toEpochMilli());
        }
    } catch (Exception e) {
      org.slf4j.LoggerFactory.getLogger(getClass()).warn("提醒保留待重试: {}", e.toString());
    }
  }
}
