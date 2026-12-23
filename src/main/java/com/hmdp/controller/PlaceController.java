package com.hmdp.controller;

import com.hmdp.dto.*;
import com.hmdp.service.*;
import com.hmdp.utils.UserHolder;
import javax.annotation.Resource;
import org.springframework.web.bind.annotation.*;

@RestController
public class PlaceController {
  @Resource private IPlaceService places;

  @GetMapping("/admin/places")
  public Result all() {
    return Result.ok(places.adminList(UserHolder.getUser().getId()));
  }

  @GetMapping("/places/nearby")
  public Result nearby(
      @RequestParam(defaultValue = "HOSPITAL") String kind,
      @RequestParam(required = false) Double x,
      @RequestParam(required = false) Double y,
      @RequestParam(defaultValue = "5000") int radius,
      @RequestParam(required = false) String tag,
      @RequestParam(defaultValue = "1") int page) {
    return Result.ok(places.nearby(kind, x, y, radius, tag, page));
  }

  @PostMapping("/admin/places")
  public Result maintain(@RequestBody PlaceFormDTO f) {
    return Result.ok(places.maintain(UserHolder.getUser().getId(), f));
  }
}
