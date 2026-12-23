package com.hmdp.controller;

import com.hmdp.dto.*;
import com.hmdp.service.*;
import com.hmdp.utils.UserHolder;
import javax.annotation.Resource;
import org.springframework.web.bind.annotation.*;

@RestController
public class ReviewController {
  @Resource private IReviewService reviews;

  @PostMapping("/reviews/{id}/reply")
  public Result reply(@PathVariable long id, @RequestBody java.util.Map<String, String> f) {
    reviews.reply(UserHolder.getUser().getId(), id, f.get("content"));
    return Result.ok();
  }

  @PostMapping("/appointments/{id}/review")
  public Result create(@PathVariable long id, @RequestBody ReviewFormDTO f) {
    return Result.ok(reviews.create(UserHolder.getUser().getId(), id, f));
  }

  @GetMapping("/reviews")
  public Result list(@RequestParam(required = false) Long doctorId) {
    return Result.ok(reviews.publicList(doctorId));
  }
}
