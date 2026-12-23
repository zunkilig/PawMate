package com.hmdp.entity;

import com.baomidou.mybatisplus.annotation.*;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.experimental.Accessors;

/** 宠物医院扩展：Doctor 对应 tb_doctor。 */
@Data
@EqualsAndHashCode(callSuper = false)
@Accessors(chain = true)
@TableName("tb_doctor")
public class Doctor implements java.io.Serializable {
  private static final long serialVersionUID = 1L;

  @TableId(value = "id", type = IdType.INPUT)
  private Long id;

  private Long hospitalId;
  private String name;
  private String specialty;
  private String title;
  private String introduction;
}
