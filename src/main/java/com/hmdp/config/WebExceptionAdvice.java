package com.hmdp.config;

import com.hmdp.dto.Result;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

@Slf4j
@RestControllerAdvice
public class WebExceptionAdvice {
  @ExceptionHandler(ResponseStatusException.class)
  public ResponseEntity<Result> status(ResponseStatusException e) {
    return ResponseEntity.status(e.getStatus()).body(Result.fail(e.getReason()));
  }

  @ExceptionHandler(IllegalArgumentException.class)
  public ResponseEntity<Result> invalid(IllegalArgumentException e) {
    return ResponseEntity.badRequest().body(Result.fail(e.getMessage()));
  }

  @ExceptionHandler(RuntimeException.class)
  public ResponseEntity<Result> failed(RuntimeException e) {
    log.error("请求处理失败", e);
    return ResponseEntity.internalServerError().body(Result.fail("服务暂时不可用，请稍后重试"));
  }
}
