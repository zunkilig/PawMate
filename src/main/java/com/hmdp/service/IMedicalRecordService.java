package com.hmdp.service;

import com.baomidou.mybatisplus.extension.service.IService;
import com.hmdp.dto.*;
import com.hmdp.entity.*;
import java.util.*;

/** 完成接诊并查询宠物主人的就诊记录。 */
public interface IMedicalRecordService extends IService<MedicalRecord> {
  void complete(long user, long id, MedicalRecordFormDTO input);

  List<Map<String, Object>> records(long owner);
}
