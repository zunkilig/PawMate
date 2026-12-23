package com.hmdp.entity;

import com.baomidou.mybatisplus.annotation.*;
import lombok.Data;
import lombok.experimental.Accessors;

@Data
@Accessors(chain = true)
@TableName("tb_note_favorite")
public class NoteFavorite {
  @TableId(type = IdType.AUTO)
  private Long id;

  private Long userId;
  private Long blogId;
}
