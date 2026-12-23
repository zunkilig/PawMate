package com.hmdp.dto;

import lombok.Data;

/** 请求参数，与 LoginFormDTO 一样只接收表单，不接受客户端指定用户身份。 */
@Data
public class MedicalRecordFormDTO {
  private String diagnosis;
  private String advice;
  private String drugNotes;
  private String checkNotes;
}
