package com.hmdp.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.hmdp.entity.MedicalRecord;
import java.util.*;
import org.apache.ibatis.annotations.Param;

public interface MedicalRecordMapper extends BaseMapper<MedicalRecord> {
  List<Map<String, Object>> selectMine(@Param("userId") long user);
}
