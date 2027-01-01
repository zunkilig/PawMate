package com.hmdp.service;

import com.baomidou.mybatisplus.extension.service.IService;
import com.hmdp.dto.*;
import com.hmdp.entity.*;
import java.util.*;

/** 查询指定医院的医生列表。 */
public interface IDoctorService extends IService<Doctor> {
  List<Map<String, Object>> doctors(long hospital);
}
