package com.hmdp.entity;

import com.baomidou.mybatisplus.annotation.*;
import lombok.Data;
import lombok.experimental.Accessors;

@Data
@Accessors(chain = true)
@TableName("tb_doctor_watch")
public class DoctorWatch {
  @TableId(type = IdType.AUTO)
  private Long id;

  private Long userId;
  private Long doctorId;
}
