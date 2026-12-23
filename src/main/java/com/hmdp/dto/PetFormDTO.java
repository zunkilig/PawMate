package com.hmdp.dto;

import lombok.Data;

/** 请求参数，与 LoginFormDTO 一样只接收表单，不接受客户端指定用户身份。 */
@Data
public class PetFormDTO {
  private String name;
  private String species;
  private String breed;
  private String notes;
  private String avatar;
  private String personality;
  private java.time.LocalDate birthday;
  private java.math.BigDecimal weight;
}
