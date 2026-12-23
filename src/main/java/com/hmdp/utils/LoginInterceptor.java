package com.hmdp.utils;

import javax.servlet.http.*;
import org.springframework.web.servlet.HandlerInterceptor;

public class LoginInterceptor implements HandlerInterceptor {
  public boolean preHandle(HttpServletRequest q, HttpServletResponse p, Object h) throws Exception {
    String u = q.getRequestURI();
    if ("GET".equals(q.getMethod())
        && (u.matches(
                "/(shop|hospitals|shop-type|hospital-types|voucher|care-coupons|doctors)(/.*)?")
            || u.equals("/blog/hot")
            || u.equals("/care-notes/hot")
            || u.equals("/stats/overview")
            || u.matches("/(blog|care-notes)/[0-9]+")
            || u.startsWith("/uploads/"))) return true;
    if (UserHolder.getUser() != null) return true;
    p.setStatus(401);
    p.setContentType("application/json;charset=UTF-8");
    p.getWriter().write("{\"success\":false,\"errorMsg\":\"请先登录\"}");
    return false;
  }
}
