package com.hmdp.config;

import com.fasterxml.jackson.databind.module.SimpleModule;
import com.fasterxml.jackson.databind.ser.std.ToStringSerializer;
import org.springframework.context.annotation.*;
import org.springframework.scheduling.annotation.EnableScheduling;

@Configuration
@EnableScheduling
public class PetCareConfig {
  @Bean
  public SimpleModule longIdModule() {
    SimpleModule m = new SimpleModule();
    m.addSerializer(Long.class, ToStringSerializer.instance);
    m.addSerializer(Long.TYPE, ToStringSerializer.instance);
    return m;
  }
}
