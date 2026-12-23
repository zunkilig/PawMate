package com.hmdp.utils;

/** 简单业务参数校验；避免让 Controller 依赖某个 Service 实现类的静态方法。 */
public final class AssertUtils {
  private AssertUtils() {}

  public static void check(boolean valid, String message) {
    if (!valid) throw new IllegalArgumentException(message);
  }
}
