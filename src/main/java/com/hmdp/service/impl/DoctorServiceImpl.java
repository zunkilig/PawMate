package com.hmdp.service.impl;

import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.hmdp.entity.Doctor;
import com.hmdp.mapper.DoctorMapper;
import com.hmdp.service.IDoctorService;
import java.util.*;
import org.springframework.stereotype.Service;

@Service
public class DoctorServiceImpl extends ServiceImpl<DoctorMapper, Doctor> implements IDoctorService {
  @Override
  public List<Map<String, Object>> doctors(long hospital) {
    return baseMapper.selectByHospital(hospital);
  }
}
