package com.hmdp.entity;

import com.baomidou.mybatisplus.annotation.*;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.experimental.Accessors;

/** 宠物医院扩展：StaffRole 对应 tb_staff_role。 */
@Data
@EqualsAndHashCode(callSuper = false)
@Accessors(chain = true)
@TableName("tb_staff_role")
public class StaffRole implements java.io.Serializable {
  private static final long serialVersionUID = 1L;

  @TableId(value = "user_id", type = IdType.INPUT)
  private Long userId;

  private String role;
  private Long doctorId;
  private Long hospitalId;
}
