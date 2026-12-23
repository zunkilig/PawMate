package com.hmdp.controller;

import com.hmdp.dto.*;
import com.hmdp.service.*;
import com.hmdp.utils.UserHolder;
import javax.annotation.Resource;
import org.springframework.web.bind.annotation.*;

/** 宠物医院扩展：Controller仅接收参数并调用Service。 */
@RestController
public class ScheduleController {
  @Resource private IScheduleService scheduleService;

  @GetMapping("/doctors/{id}/schedules")
  public Result list(@PathVariable long id) {
    return Result.ok(scheduleService.schedules(id));
  }

  @PostMapping("/admin/schedules")
  public Result create(@RequestBody ScheduleFormDTO input) {
    scheduleService.addSchedule(UserHolder.getUser().getId(), input);
    return Result.ok();
  }
}
