package com.hmdp.controller;

import com.hmdp.dto.*;
import com.hmdp.service.*;
import com.hmdp.utils.UserHolder;
import javax.annotation.Resource;
import org.springframework.web.bind.annotation.*;

/** 宠物医院扩展：Controller仅接收参数并调用Service。 */
@RestController
@RequestMapping("/pets")
public class PetController {
  @Resource private IPetService petService;

  @GetMapping
  public Result list() {
    return Result.ok(petService.pets(UserHolder.getUser().getId()));
  }

  @PostMapping
  public Result create(@RequestBody PetFormDTO input) {
    return Result.ok(petService.savePet(null, UserHolder.getUser().getId(), input));
  }

  @PutMapping("/{id}")
  public Result update(@PathVariable Long id, @RequestBody PetFormDTO input) {
    return Result.ok(petService.savePet(id, UserHolder.getUser().getId(), input));
  }
}
