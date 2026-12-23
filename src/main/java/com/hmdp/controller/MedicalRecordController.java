package com.hmdp.controller;

import com.hmdp.dto.*;
import com.hmdp.service.*;
import com.hmdp.utils.UserHolder;
import javax.annotation.Resource;
import org.springframework.web.bind.annotation.*;

/** 宠物医院扩展：Controller仅接收参数并调用Service。 */
@RestController
public class MedicalRecordController {
  @Resource private IMedicalRecordService medicalRecordService;

  @GetMapping("/medical-records")
  public Result mine() {
    return Result.ok(medicalRecordService.records(UserHolder.getUser().getId()));
  }

  @PostMapping("/staff/appointments/{id}/complete")
  public Result complete(@PathVariable long id, @RequestBody MedicalRecordFormDTO input) {
    medicalRecordService.complete(UserHolder.getUser().getId(), id, input);
    return Result.ok();
  }
}
