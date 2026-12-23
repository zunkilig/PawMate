package com.hmdp.service;

import com.baomidou.mybatisplus.extension.service.IService;
import com.hmdp.entity.*;
import java.util.*;

public interface INotificationService extends IService<Notification> {
  void send(long user, String key, String title, String body);

  List<Notification> mine(long user);

  void read(long user, long id);
}
