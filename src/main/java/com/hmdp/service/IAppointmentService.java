package com.hmdp.service;

import com.baomidou.mybatisplus.extension.service.IService;
import com.hmdp.dto.*;
import com.hmdp.entity.*;
import java.util.*;

/** 创建、查询和取消门诊预约。 */
public interface IAppointmentService extends IService<Appointment> {
  long book(long user, AppointmentFormDTO input);

  void cancel(long user, long id);

  List<Map<String, Object>> appointments(long user);

  List<Map<String, Object>> staffAppointments(long user);
}
