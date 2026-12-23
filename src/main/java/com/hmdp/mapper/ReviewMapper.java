package com.hmdp.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.hmdp.entity.Review;
import java.util.*;
import org.apache.ibatis.annotations.Param;

public interface ReviewMapper extends BaseMapper<Review> {
  List<Map<String, Object>> publicList(@Param("doctor") Long doctor);
}
