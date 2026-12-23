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
public class DoctorWatchServiceImpl extends ServiceImpl<DoctorWatchMapper, DoctorWatch>
    implements IDoctorWatchService {
  @Resource private DoctorMapper doctors;

  public void watch(long user, long doctor, boolean on) {
    check(doctors.selectById(doctor) != null, "医生不存在");
    if (on) {
      try {
        save(new DoctorWatch().setUserId(user).setDoctorId(doctor));
      } catch (org.springframework.dao.DuplicateKeyException ignored) {
      }
    } else
      remove(
          new com.baomidou.mybatisplus.core.conditions.query.QueryWrapper<DoctorWatch>()
              .eq("user_id", user)
              .eq("doctor_id", doctor));
  }
}
