package com.hmdp.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.hmdp.entity.Blog;
import java.util.List;
import org.apache.ibatis.annotations.Param;

/** 点评原有Mapper：额外增加收件箱重建查询。 */
public interface BlogMapper extends BaseMapper<Blog> {
  List<Blog> selectFollowFeed(@Param("userId") Long userId);
}
