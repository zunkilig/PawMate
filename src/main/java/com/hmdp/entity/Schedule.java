package com.hmdp.entity;

import com.baomidou.mybatisplus.annotation.*;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.experimental.Accessors;

/** 宠物医院扩展：Schedule 对应 tb_schedule。 */
@Data
@EqualsAndHashCode(callSuper = false)
@Accessors(chain = true)
@TableName("tb_schedule")
public class Schedule implements java.io.Serializable {
  private static final long serialVersionUID = 1L;

  @TableId(value = "id", type = IdType.AUTO)
  private Long id;

  private Long doctorId;
  private java.time.LocalDateTime startTime;
  private java.time.LocalDateTime endTime;
  private Integer capacity;
  private Integer remaining;
  private String bookingType;
  private java.time.LocalDateTime releaseTime;
  private Integer closedFlag;
  private Integer publishedFlag;
}
