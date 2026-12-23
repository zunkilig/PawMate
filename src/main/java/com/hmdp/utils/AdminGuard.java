package com.hmdp.utils;

import java.util.Arrays;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ResponseStatusException;

@Component
public class AdminGuard {
  @Value("${petcare.admin-ids:}")
  private String adminIds;

  public void requireAdmin() {
    if (UserHolder.getUser() == null
        || Arrays.stream(adminIds.split(","))
            .noneMatch(s -> s.trim().equals(UserHolder.getUser().getId().toString())))
      throw new ResponseStatusException(HttpStatus.FORBIDDEN, "需要医院管理员权限");
  }
}
