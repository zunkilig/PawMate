package com.hmdp.entity;

import com.baomidou.mybatisplus.annotation.*;
import lombok.Data;
import lombok.experimental.Accessors;

@Data
@Accessors(chain = true)
@TableName("tb_reminder")
public class Reminder {
  @TableId(type = IdType.AUTO)
  private Long id;

  private Long userId;
  private Long petId;
  private String title;
  private java.time.LocalDateTime dueTime;
  private String status;
  private Integer version;
}
