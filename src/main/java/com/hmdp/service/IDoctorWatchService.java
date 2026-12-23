package com.hmdp.service;

import com.baomidou.mybatisplus.extension.service.IService;
import com.hmdp.entity.*;
import java.util.*;

public interface IDoctorWatchService extends IService<DoctorWatch> {
  void watch(long user, long doctor, boolean on);
}
