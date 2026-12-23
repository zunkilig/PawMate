package com.hmdp.controller;

import com.hmdp.dto.*;
import com.hmdp.service.*;
import com.hmdp.utils.UserHolder;
import javax.annotation.Resource;
import org.springframework.web.bind.annotation.*;

@RestController
public class ExpertBookingController {
  @Resource private IExpertBookingService expert;
  @Resource private IDoctorWatchService watches;

  private long user() {
    return UserHolder.getUser().getId();
  }

  @PostMapping("/expert-bookings")
  public Result request(@RequestBody AppointmentFormDTO f) {
    return Result.ok(String.valueOf(expert.request(user(), f)));
  }

  @GetMapping("/expert-bookings/{id}")
  public Result status(@PathVariable long id) {
    return Result.ok(expert.status(user(), id));
  }

  @PostMapping("/admin/schedules/{id}/publish")
  public Result publish(@PathVariable long id) {
    expert.publish(user(), id);
    return Result.ok();
  }

  @PostMapping("/admin/schedules/{id}/close")
  public Result close(@PathVariable long id) {
    expert.close(user(), id);
    return Result.ok();
  }

  @GetMapping("/admin/schedules/{id}/reconcile")
  public Result reconcile(@PathVariable long id) {
    return Result.ok(expert.reconcile(user(), id));
  }

  @PutMapping("/doctors/{id}/watch/{on}")
  public Result watch(@PathVariable long id, @PathVariable boolean on) {
    watches.watch(user(), id, on);
    return Result.ok();
  }
}
