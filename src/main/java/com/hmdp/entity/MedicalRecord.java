package com.hmdp.entity;

import com.baomidou.mybatisplus.annotation.*;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.experimental.Accessors;

/** 宠物医院扩展：MedicalRecord 对应 tb_medical_record。 */
@Data
@EqualsAndHashCode(callSuper = false)
@Accessors(chain = true)
@TableName("tb_medical_record")
public class MedicalRecord implements java.io.Serializable {
  private static final long serialVersionUID = 1L;

  @TableId(value = "appointment_id", type = IdType.INPUT)
  private Long appointmentId;

  private Long doctorId;
  private Long operatorId;
  private String diagnosis;
  private String advice;
  private String drugNotes;
  private String checkNotes;
  private java.time.LocalDateTime createTime;
}
