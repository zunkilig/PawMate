package com.hmdp.controller;

import com.hmdp.dto.*;
import com.hmdp.service.*;
import com.hmdp.utils.UserHolder;
import javax.annotation.Resource;
import org.springframework.web.bind.annotation.*;

/** 宠物医院扩展：Controller仅接收参数并调用Service。 */
@RestController
public class StaffController {
  @Resource private IStaffRoleService staffRoleService;
  @Resource private IAppointmentService appointmentService;

  @GetMapping("/staff/me")
  public Result me() {
    return Result.ok(staffRoleService.role(UserHolder.getUser().getId()));
  }

  @GetMapping("/staff/appointments")
  public Result appointments() {
    return Result.ok(appointmentService.staffAppointments(UserHolder.getUser().getId()));
  }
}
