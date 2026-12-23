package com.hmdp.service;

import com.baomidou.mybatisplus.extension.service.IService;
import com.hmdp.entity.*;
import java.util.*;

public interface IPetCheckinService extends IService<PetCheckin> {
  Map<String, Object> mark(long user, long pet, String kind);

  Map<String, Object> calendar(long user, long pet, String kind, String month);
}
