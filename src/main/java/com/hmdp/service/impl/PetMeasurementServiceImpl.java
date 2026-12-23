package com.hmdp.service.impl;

import static com.hmdp.utils.AssertUtils.check;

import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.hmdp.entity.*;
import com.hmdp.mapper.*;
import com.hmdp.service.*;
import com.hmdp.utils.*;
import java.time.*;
import java.util.*;
import javax.annotation.Resource;
import org.springframework.stereotype.Service;

@Service
public class PetMeasurementServiceImpl extends ServiceImpl<PetMeasurementMapper, PetMeasurement>
    implements IPetMeasurementService {
  @Resource private PawAccess access;

  public long record(long user, long pet, java.math.BigDecimal w) {
    access.pet(user, pet);
    check(
        w != null && w.signum() > 0 && w.compareTo(new java.math.BigDecimal("9999")) < 0, "体重不正确");
    PetMeasurement r =
        new PetMeasurement().setPetId(pet).setWeight(w).setMeasuredAt(LocalDateTime.now());
    save(r);
    return r.getId();
  }

  public List<PetMeasurement> history(long user, long pet) {
    access.pet(user, pet);
    return query().eq("pet_id", pet).orderByDesc("measured_at").last("LIMIT 100").list();
  }
}
