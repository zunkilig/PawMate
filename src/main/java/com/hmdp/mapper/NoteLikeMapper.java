package com.hmdp.mapper;

import com.hmdp.entity.NoteLike;
import java.util.List;
import org.apache.ibatis.annotations.Param;

public interface NoteLikeMapper {
  int countByUser(@Param("blogId") Long blogId, @Param("userId") Long userId);

  int insertLike(
      @Param("blogId") Long blogId,
      @Param("userId") Long userId,
      @Param("createdAt") long createdAt);

  int deleteLike(@Param("blogId") Long blogId, @Param("userId") Long userId);

  List<NoteLike> selectByBlog(@Param("blogId") Long blogId);
}
