package com.hmdp.service;

import com.baomidou.mybatisplus.extension.service.IService;
import com.hmdp.dto.*;
import com.hmdp.entity.*;
import java.util.*;

/** 查询和维护宠物主人的宠物档案。 */
public interface IPetService extends IService<Pet> {
  List<Map<String, Object>> pets(long owner);

  long savePet(Long id, long owner, PetFormDTO input);
}
