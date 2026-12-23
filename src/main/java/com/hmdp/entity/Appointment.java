package com.hmdp.entity;

import com.baomidou.mybatisplus.annotation.*;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.experimental.Accessors;

/** 宠物医院扩展：Appointment 对应 tb_appointment。 */
@Data
@EqualsAndHashCode(callSuper = false)
@Accessors(chain = true)
@TableName("tb_appointment")
public class Appointment implements java.io.Serializable {
  private static final long serialVersionUID = 1L;

  @TableId(value = "id", type = IdType.INPUT)
  private Long id;

  private Long userId;
  private Long petId;
  private Long scheduleId;
  private String reason;
  private String status;
  private Integer activeFlag;
  private java.time.LocalDateTime createTime;
  private java.time.LocalDateTime cancelTime;
}
