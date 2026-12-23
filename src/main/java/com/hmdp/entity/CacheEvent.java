package com.hmdp.entity;

import com.baomidou.mybatisplus.annotation.*;
import lombok.Data;
import lombok.experimental.Accessors;

@Data
@Accessors(chain = true)
@TableName("tb_cache_event")
public class CacheEvent {
  @TableId(type = IdType.AUTO)
  private Long id;

  private Long shopId;
  private Integer processed;
}
