package com.hmdp.service;

import com.baomidou.mybatisplus.extension.service.IService;
import com.hmdp.dto.ReminderFormDTO;
import com.hmdp.entity.*;
import java.util.*;

public interface IReminderService extends IService<Reminder> {
  long schedule(long user, Long id, ReminderFormDTO f);

  void cancel(long user, long id);

  List<Reminder> mine(long user);

  void deliver(long id);
}
