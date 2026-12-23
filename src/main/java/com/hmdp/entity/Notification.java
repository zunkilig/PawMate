package com.hmdp.entity;

import com.baomidou.mybatisplus.annotation.*;
import lombok.Data;
import lombok.experimental.Accessors;

@Data
@Accessors(chain = true)
@TableName("tb_notification")
public class Notification {
  @TableId(type = IdType.AUTO)
  private Long id;

  private Long userId;
  private String bizKey;
  private String title;
  private String body;
  private Integer readFlag;
  private java.time.LocalDateTime createTime;
}
