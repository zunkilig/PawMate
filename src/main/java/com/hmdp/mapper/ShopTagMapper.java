package com.hmdp.mapper;

import java.util.*;
import org.apache.ibatis.annotations.Param;

public interface ShopTagMapper {
  List<Map<String, Object>> all();

  void clear(@Param("id") long id);

  void add(@Param("id") long id, @Param("tag") String tag);
}
