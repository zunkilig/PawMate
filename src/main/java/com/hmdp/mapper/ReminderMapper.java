package com.hmdp.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.hmdp.entity.Reminder;
import java.util.*;
import org.apache.ibatis.annotations.Param;

public interface ReminderMapper extends BaseMapper<Reminder> {
  Reminder lock(@Param("id") long id);
}
