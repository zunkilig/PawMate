package com.hmdp.controller;

import com.hmdp.dto.Result;
import com.hmdp.service.IStatisticsService;
import com.hmdp.utils.UserHolder;
import javax.annotation.Resource;
import org.springframework.web.bind.annotation.*;

@RestController
public class StatisticsController {
  @Resource private IStatisticsService statisticsService;

  @GetMapping("/stats/overview")
  public Result overview() {
    return Result.ok(statisticsService.overview());
  }

  @GetMapping("/admin/overview")
  public Result adminOverview() {
    return Result.ok(statisticsService.adminOverview(UserHolder.getUser().getId()));
  }
}
