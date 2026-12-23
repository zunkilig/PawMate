package com.hmdp.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.hmdp.entity.Appointment;
import java.util.*;
import org.apache.ibatis.annotations.Param;

public interface AppointmentMapper extends BaseMapper<Appointment> {
  Appointment selectForUpdate(@Param("id") Long id);

  Appointment selectOwnedForUpdate(@Param("id") Long id, @Param("userId") long user);

  int cancelOwned(@Param("id") Long id);

  int complete(@Param("id") Long id);

  List<Map<String, Object>> selectMine(@Param("userId") long user);

  List<Map<String, Object>> selectForStaff(@Param("doctorId") Long doctorId);
}
