package com.hmdp.service;

import com.baomidou.mybatisplus.extension.service.IService;
import com.hmdp.dto.*;
import com.hmdp.entity.*;
import java.util.*;

/** 业务接口，命名与黑马点评 IShopService 保持一致。 */
public interface IMedicalRecordService extends IService<MedicalRecord> {
  void complete(long user, long id, MedicalRecordFormDTO input);

  List<Map<String, Object>> records(long owner);
}
