package com.hmdp.entity;

import com.baomidou.mybatisplus.annotation.*;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.experimental.Accessors;

/** 宠物医院扩展：Pet 对应 tb_pet。 */
@Data
@EqualsAndHashCode(callSuper = false)
@Accessors(chain = true)
@TableName("tb_pet")
public class Pet implements java.io.Serializable {
  private static final long serialVersionUID = 1L;

  @TableId(value = "id", type = IdType.INPUT)
  private Long id;

  private Long ownerId;
  private String name;
  private String species;
  private String breed;
  private java.time.LocalDate birthday;
  private java.math.BigDecimal weight;
  private String notes;
  private String avatar;
  private String personality;
  private java.time.LocalDateTime createTime;
}
