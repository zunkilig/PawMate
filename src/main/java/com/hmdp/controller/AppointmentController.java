package com.hmdp.controller;

import com.hmdp.dto.*;
import com.hmdp.service.*;
import com.hmdp.utils.UserHolder;
import javax.annotation.Resource;
import org.springframework.web.bind.annotation.*;

/** 宠物医院扩展：Controller仅接收参数并调用Service。 */
@RestController
@RequestMapping("/appointments")
public class AppointmentController {
  @Resource private IAppointmentService appointmentService;

  @GetMapping
  public Result list() {
    return Result.ok(appointmentService.appointments(UserHolder.getUser().getId()));
  }

  @PostMapping
  public Result book(@RequestBody AppointmentFormDTO input) {
    return Result.ok(appointmentService.book(UserHolder.getUser().getId(), input));
  }

  @PostMapping("/{id}/cancel")
  public Result cancel(@PathVariable long id) {
    appointmentService.cancel(UserHolder.getUser().getId(), id);
    return Result.ok();
  }
}
