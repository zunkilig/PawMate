package com.hmdp.service;

import com.baomidou.mybatisplus.extension.service.IService;
import com.hmdp.dto.*;
import com.hmdp.entity.*;
import java.util.*;

/** 业务接口，命名与黑马点评 IShopService 保持一致。 */
public interface IPetService extends IService<Pet> {
  List<Map<String, Object>> pets(long owner);

  long savePet(Long id, long owner, PetFormDTO input);
}
