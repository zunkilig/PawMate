package com.hmdp.service;

import com.baomidou.mybatisplus.extension.service.IService;
import com.hmdp.dto.*;
import com.hmdp.entity.*;
import java.util.*;

/** 查询和维护医生排班。 */
public interface IScheduleService extends IService<Schedule> {
  List<Map<String, Object>> schedules(long doctor);

  void addSchedule(long user, ScheduleFormDTO input);
}
