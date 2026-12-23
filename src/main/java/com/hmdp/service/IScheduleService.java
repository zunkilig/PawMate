package com.hmdp.service;

import com.baomidou.mybatisplus.extension.service.IService;
import com.hmdp.dto.*;
import com.hmdp.entity.*;
import java.util.*;

/** 业务接口，命名与黑马点评 IShopService 保持一致。 */
public interface IScheduleService extends IService<Schedule> {
  List<Map<String, Object>> schedules(long doctor);

  void addSchedule(long user, ScheduleFormDTO input);
}
