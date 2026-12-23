package com.hmdp.controller;

import com.hmdp.dto.*;
import com.hmdp.service.*;
import javax.annotation.Resource;
import org.springframework.web.bind.annotation.*;

/** 宠物医院扩展：Controller仅接收参数并调用Service。 */
@RestController
public class DoctorController {
  @Resource private IDoctorService doctorService;

  @GetMapping("/hospitals/{id}/doctors")
  public Result list(@PathVariable long id) {
    return Result.ok(doctorService.doctors(id));
  }
}
