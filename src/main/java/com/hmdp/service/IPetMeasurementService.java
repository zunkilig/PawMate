package com.hmdp.service;

import com.baomidou.mybatisplus.extension.service.IService;
import com.hmdp.entity.*;
import java.util.*;

public interface IPetMeasurementService extends IService<PetMeasurement> {
  long record(long user, long pet, java.math.BigDecimal weight);

  List<PetMeasurement> history(long user, long pet);
}
