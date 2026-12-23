package com.hmdp.entity;

import com.baomidou.mybatisplus.annotation.*;
import lombok.Data;
import lombok.experimental.Accessors;

@Data
@Accessors(chain = true)
@TableName("tb_review")
public class Review {
  @TableId(type = IdType.AUTO)
  private Long id;

  private Long appointmentId;
  private Long userId;
  private Long hospitalId;
  private Long doctorId;
  private Integer communication;
  private Integer waiting;
  private Integer friendliness;
  private String content;
  private String reply;
  private java.time.LocalDateTime createTime;
}
