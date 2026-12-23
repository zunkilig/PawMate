package com.hmdp.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.hmdp.entity.Schedule;
import java.util.*;
import org.apache.ibatis.annotations.Param;

public interface ScheduleMapper extends BaseMapper<Schedule> {
  int reservePublication(@Param("id") long id);

  List<Map<String, Object>> selectAvailable(
      @Param("doctorId") long doctorId,
      @Param("now") java.time.LocalDateTime now,
      @Param("until") java.time.LocalDateTime until);

  Schedule selectForUpdate(@Param("id") Long id);

  int decreaseStock(@Param("id") Long id);

  int restoreStock(@Param("id") Long id);

  int countOverlaps(
      @Param("doctorId") Long doctorId,
      @Param("startTime") java.time.LocalDateTime start,
      @Param("endTime") java.time.LocalDateTime end);
}
