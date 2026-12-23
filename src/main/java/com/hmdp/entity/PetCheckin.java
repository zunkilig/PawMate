package com.hmdp.entity;

import com.baomidou.mybatisplus.annotation.*;
import lombok.Data;
import lombok.experimental.Accessors;

@Data
@Accessors(chain = true)
@TableName("tb_pet_checkin")
public class PetCheckin {
  @TableId(type = IdType.AUTO)
  private Long id;

  private Long petId;
  private String kind;
  private java.time.LocalDate checkDay;
}
