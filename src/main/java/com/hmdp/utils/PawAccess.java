package com.hmdp.utils;

import com.hmdp.entity.Pet;
import com.hmdp.mapper.PetMapper;
import javax.annotation.Resource;
import org.springframework.stereotype.Component;

@Component
public class PawAccess {
  @Resource private PetMapper pets;

  public Pet pet(long owner, long id) {
    Pet p = pets.selectById(id);
    AssertUtils.check(p != null && p.getOwnerId() == owner, "宠物不存在或不属于当前用户");
    return p;
  }
}
