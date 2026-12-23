package com.hmdp.controller;

import com.hmdp.dto.*;
import com.hmdp.service.*;
import com.hmdp.utils.UserHolder;
import java.util.*;
import javax.annotation.Resource;
import org.springframework.web.bind.annotation.*;

@RestController
public class CommunityInteractionController {
  @Resource private INoteFavoriteService notes;
  @Resource private IStaffRoleService roles;
  @Resource private IReviewService reviews;

  @PutMapping("/care-notes/{id}/favorite/{on}")
  public Result favorite(@PathVariable long id, @PathVariable boolean on) {
    notes.favorite(UserHolder.getUser().getId(), id, on);
    return Result.ok();
  }

  @GetMapping("/care-notes/favorites")
  public Result mine() {
    return Result.ok(notes.mine(UserHolder.getUser().getId()));
  }

  @PostMapping("/care-notes/{id}/comments")
  public Result comment(@PathVariable long id, @RequestBody Map<String, String> f) {
    return Result.ok(notes.comment(UserHolder.getUser().getId(), id, f.get("content")));
  }

  @GetMapping("/care-notes/{id}/comments")
  public Result comments(@PathVariable long id) {
    return Result.ok(notes.comments(id));
  }

  @DeleteMapping("/admin/reviews/{id}")
  public Result moderate(@PathVariable long id) {
    roles.requireAdmin(UserHolder.getUser().getId());
    reviews.removeById(id);
    return Result.ok();
  }
}
