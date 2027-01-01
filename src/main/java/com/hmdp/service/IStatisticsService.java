package com.hmdp.service;

import com.hmdp.dto.*;
import com.hmdp.entity.*;
import java.util.*;

/** 记录医院访问量并提供统计概览。 */
public interface IStatisticsService {
  void visit(
      long hospital,
      javax.servlet.http.HttpServletRequest request,
      javax.servlet.http.HttpServletResponse response);

  Map<String, Object> overview();

  Map<String, Object> adminOverview(long user);
}
