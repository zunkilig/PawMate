package com.hmdp.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.hmdp.entity.Doctor;
import java.util.*;
import org.apache.ibatis.annotations.Param;

public interface DoctorMapper extends BaseMapper<Doctor> {
  List<Map<String, Object>> selectByHospital(@Param("hospitalId") long hospitalId);

  Doctor selectForUpdate(@Param("id") Long id);
}
