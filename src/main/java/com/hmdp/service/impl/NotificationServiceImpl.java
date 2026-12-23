package com.hmdp.service.impl;

import static com.hmdp.utils.AssertUtils.check;

import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.hmdp.entity.*;
import com.hmdp.mapper.*;
import com.hmdp.service.*;
import com.hmdp.utils.*;
import java.time.*;
import java.util.*;
import org.springframework.stereotype.Service;

@Service
public class NotificationServiceImpl extends ServiceImpl<NotificationMapper, Notification>
    implements INotificationService {
  public void send(long user, String key, String title, String body) {
    try {
      save(
          new Notification()
              .setUserId(user)
              .setBizKey(key)
              .setTitle(title)
              .setBody(body)
              .setReadFlag(0));
    } catch (org.springframework.dao.DuplicateKeyException ignored) {
    }
  }

  public List<Notification> mine(long user) {
    return query().eq("user_id", user).orderByDesc("id").last("LIMIT 100").list();
  }

  public void read(long user, long id) {
    check(update().set("read_flag", 1).eq("id", id).eq("user_id", user).update(), "消息不存在");
  }
}
