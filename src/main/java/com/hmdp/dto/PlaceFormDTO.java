package com.hmdp.dto;

import lombok.Data;

@Data
public class PlaceFormDTO {
  private com.hmdp.entity.Shop place;
  private java.util.List<String> tags;
}
