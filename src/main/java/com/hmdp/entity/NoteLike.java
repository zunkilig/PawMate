package com.hmdp.entity;

import lombok.Data;

/** 点赞关系以(blog_id,user_id)为联合主键，通过自定义Mapper操作。 */
@Data
public class NoteLike {
  private Long blogId;
  private Long userId;
  private Long createdAt;
}
