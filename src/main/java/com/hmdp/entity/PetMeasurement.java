package com.hmdp.entity;

import com.baomidou.mybatisplus.annotation.*;
import lombok.Data;
import lombok.experimental.Accessors;

@Data
@Accessors(chain = true)
@TableName("tb_pet_measurement")
public class PetMeasurement {
  @TableId(type = IdType.AUTO)
  private Long id;

  private Long petId;
  private java.math.BigDecimal weight;
  private java.time.LocalDateTime measuredAt;
}
