package com.hmdp.service.impl;

import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.hmdp.entity.StaffRole;
import com.hmdp.mapper.StaffRoleMapper;
import com.hmdp.service.IStaffRoleService;
import java.util.*;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

@Service
public class StaffRoleServiceImpl extends ServiceImpl<StaffRoleMapper, StaffRole>
    implements IStaffRoleService {
  @Override
  public Map<String, Object> role(long user) {
    StaffRole role = getById(user);
    if (role == null) return Map.of("role", "OWNER");
    Map<String, Object> result = new LinkedHashMap<>();
    result.put("user_id", role.getUserId());
    result.put("role", role.getRole());
    if (role.getDoctorId() != null) result.put("doctor_id", role.getDoctorId());
    if (role.getHospitalId() != null) result.put("hospital_id", role.getHospitalId());
    return result;
  }

  @Override
  public StaffRole requireStaff(long user) {
    StaffRole role = getById(user);
    if (role == null || !Arrays.asList("ADMIN", "DOCTOR").contains(role.getRole()))
      throw new ResponseStatusException(HttpStatus.FORBIDDEN, "仅医院工作人员可操作");
    return role;
  }

  @Override
  public void requireAdmin(long user) {
    if (!"ADMIN".equals(requireStaff(user).getRole()))
      throw new ResponseStatusException(HttpStatus.FORBIDDEN, "仅管理员可操作");
  }
}
