package com.hmdp.controller;

import com.hmdp.dto.*;
import com.hmdp.service.*;
import org.springframework.web.bind.annotation.*;

/** 宠物医院扩展：Controller仅接收参数并调用Service。 */
@RestController
public class HealthController {
  @GetMapping("/health")
  public Result health() {
    return Result.ok("pet-care-platform");
  }
}
