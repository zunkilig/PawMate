package com.hmdp.dto;

import lombok.Data;

@Data
public class ReviewFormDTO {
  private Integer communication;
  private Integer waiting;
  private Integer friendliness;
  private String content;
}
