package com.hmdp.dto;

import lombok.Data;

/** 请求参数，与 LoginFormDTO 一样只接收表单，不接受客户端指定用户身份。 */
@Data
public class ScheduleFormDTO {
  private Long doctorId;
  private java.time.LocalDateTime startTime;
  private java.time.LocalDateTime endTime;
  private Integer capacity;
  private String bookingType;
  private java.time.LocalDateTime releaseTime;
}
