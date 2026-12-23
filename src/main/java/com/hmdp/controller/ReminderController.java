package com.hmdp.controller;

import com.hmdp.dto.*;
import com.hmdp.service.*;
import com.hmdp.utils.UserHolder;
import javax.annotation.Resource;
import org.springframework.web.bind.annotation.*;

@RestController
public class ReminderController {
  @Resource private IReminderService reminders;
  @Resource private INotificationService notes;

  private long user() {
    return UserHolder.getUser().getId();
  }

  @GetMapping("/reminders")
  public Result mine() {
    return Result.ok(reminders.mine(user()));
  }

  @PostMapping("/reminders")
  public Result create(@RequestBody ReminderFormDTO f) {
    return Result.ok(reminders.schedule(user(), null, f));
  }

  @PutMapping("/reminders/{id}")
  public Result update(@PathVariable long id, @RequestBody ReminderFormDTO f) {
    return Result.ok(reminders.schedule(user(), id, f));
  }

  @PostMapping("/reminders/{id}/cancel")
  public Result cancel(@PathVariable long id) {
    reminders.cancel(user(), id);
    return Result.ok();
  }

  @GetMapping("/notifications")
  public Result notices() {
    return Result.ok(notes.mine(user()));
  }

  @PostMapping("/notifications/{id}/read")
  public Result read(@PathVariable long id) {
    notes.read(user(), id);
    return Result.ok();
  }
}
