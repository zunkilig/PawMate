package com.hmdp.controller;

import com.hmdp.dto.*;
import com.hmdp.service.*;
import com.hmdp.utils.UserHolder;
import java.time.*;
import java.util.*;
import javax.annotation.Resource;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/pets/{pet}")
public class PetHealthController {
  @Resource private IPetCheckinService checkins;
  @Resource private IPetMeasurementService measures;

  @PostMapping("/checkins/{kind}")
  public Result mark(@PathVariable long pet, @PathVariable String kind) {
    return Result.ok(checkins.mark(UserHolder.getUser().getId(), pet, kind));
  }

  @GetMapping("/checkins")
  public Result calendar(
      @PathVariable long pet,
      @RequestParam(defaultValue = "FEED") String kind,
      @RequestParam(required = false) String month) {
    return Result.ok(
        checkins.calendar(
            UserHolder.getUser().getId(),
            pet,
            kind,
            month == null ? YearMonth.now().toString() : month));
  }

  @PostMapping("/weights")
  public Result record(@PathVariable long pet, @RequestBody Map<String, java.math.BigDecimal> f) {
    return Result.ok(measures.record(UserHolder.getUser().getId(), pet, f.get("weight")));
  }

  @GetMapping("/weights")
  public Result history(@PathVariable long pet) {
    return Result.ok(measures.history(UserHolder.getUser().getId(), pet));
  }
}
