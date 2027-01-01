package com.hmdp.service;

import com.baomidou.mybatisplus.extension.service.IService;
import com.hmdp.dto.*;
import com.hmdp.entity.*;
import java.util.*;

/** 查询用户角色并校验工作人员权限。 */
public interface IStaffRoleService extends IService<StaffRole> {
  Map<String, Object> role(long user);

  StaffRole requireStaff(long user);

  void requireAdmin(long user);
}
