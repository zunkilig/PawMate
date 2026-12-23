package com.hmdp.dto;

import lombok.Data;

@Data
public class ReminderFormDTO {
  private Long petId;
  private String title;
  private java.time.LocalDateTime dueTime;
}
