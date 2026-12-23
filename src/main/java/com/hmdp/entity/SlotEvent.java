package com.hmdp.entity;

import com.baomidou.mybatisplus.annotation.*;
import lombok.Data;
import lombok.experimental.Accessors;

@Data
@Accessors(chain = true)
@TableName("tb_slot_event")
public class SlotEvent {
  @TableId(type = IdType.AUTO)
  private Long id;

  private Long appointmentId;
  private Long scheduleId;
  private Long petId;
  private Integer processed;
}
