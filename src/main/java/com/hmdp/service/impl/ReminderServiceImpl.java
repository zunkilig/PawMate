package com.hmdp.service.impl;

import static com.hmdp.utils.AssertUtils.check;

import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.hmdp.dto.ReminderFormDTO;
import com.hmdp.entity.*;
import com.hmdp.mapper.*;
import com.hmdp.service.*;
import com.hmdp.utils.*;
import java.time.*;
import java.util.*;
import javax.annotation.Resource;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class ReminderServiceImpl extends ServiceImpl<ReminderMapper, Reminder>
    implements IReminderService {
  @Resource private PawAccess access;
  @Resource private INotificationService notifications;
  @Resource private org.springframework.data.redis.core.StringRedisTemplate redis;

  @Transactional
  public long schedule(long user, Long id, ReminderFormDTO f) {
    check(f != null && f.getPetId() != null && f.getDueTime() != null, "请填写提醒信息");
    access.pet(user, f.getPetId());
    check(
        f.getTitle() != null && !f.getTitle().isBlank() && f.getTitle().length() <= 100,
        "提醒标题最多100字");
    check(f.getDueTime().isAfter(LocalDateTime.now()), "提醒时间应在未来");
    Reminder r = id == null ? new Reminder().setUserId(user).setVersion(0) : baseMapper.lock(id);
    check(r != null && r.getUserId() == user, "提醒不存在");
    r.setPetId(f.getPetId())
        .setTitle(f.getTitle())
        .setDueTime(f.getDueTime())
        .setVersion(r.getVersion() + 1)
        .setStatus("WAITING");
    saveOrUpdate(r);
    org.springframework.transaction.support.TransactionSynchronizationManager
        .registerSynchronization(
            new org.springframework.transaction.support.TransactionSynchronization() {
              public void afterCommit() {
                try {
                  redis
                      .opsForZSet()
                      .add(
                          "paw:reminders",
                          r.getId().toString(),
                          r.getDueTime()
                              .atZone(ZoneId.of("Asia/Shanghai"))
                              .toInstant()
                              .toEpochMilli());
                } catch (Exception ignored) {
                }
              }
            });
    return r.getId();
  }

  @Transactional
  public void cancel(long user, long id) {
    Reminder r = baseMapper.lock(id);
    check(r != null && r.getUserId() == user, "提醒不存在");
    r.setStatus("CANCELLED").setVersion(r.getVersion() + 1);
    updateById(r);
  }

  public List<Reminder> mine(long user) {
    return query().eq("user_id", user).orderByAsc("due_time").list();
  }

  @Transactional
  public void deliver(long id) {
    Reminder r = baseMapper.lock(id);
    if (r == null
        || !"WAITING".equals(r.getStatus())
        || r.getDueTime().isAfter(LocalDateTime.now())) return;
    notifications.send(
        r.getUserId(),
        "reminder:" + id + ":" + r.getVersion(),
        r.getTitle(),
        "您为宠物设置的提醒已到期，请查看健康日历。");
    r.setStatus("SENT");
    updateById(r);
  }
}
