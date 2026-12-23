package com.hmdp.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.hmdp.entity.Appointment;
import com.hmdp.mapper.*;
import com.hmdp.service.*;
import java.time.LocalDate;
import java.util.*;
import java.util.concurrent.TimeUnit;
import javax.annotation.Resource;
import javax.servlet.http.*;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;

@Service
public class StatisticsServiceImpl implements IStatisticsService {
  @Resource private StringRedisTemplate redis;
  @Resource private ShopMapper shopMapper;
  @Resource private DoctorMapper doctorMapper;
  @Resource private AppointmentMapper appointmentMapper;
  @Resource private IStaffRoleService staffRoleService;

  @Override
  public void visit(long hospital, HttpServletRequest request, HttpServletResponse response) {
    String visitor = null;
    if (request.getCookies() != null)
      for (Cookie cookie : request.getCookies())
        if ("petcare_visitor".equals(cookie.getName())
            && cookie.getValue().matches("[a-f0-9-]{36}")) visitor = cookie.getValue();
    if (visitor == null) {
      visitor = UUID.randomUUID().toString();
      response.addHeader(
          "Set-Cookie",
          "petcare_visitor=" + visitor + "; Path=/; HttpOnly; SameSite=Lax; Max-Age=31536000");
    }
    for (String key :
        new String[] {
          "petcare:uv:" + LocalDate.now(), "petcare:uv:hospital:" + hospital + ":" + LocalDate.now()
        }) {
      redis.opsForHyperLogLog().add(key, visitor);
      redis.expire(key, 35, TimeUnit.DAYS);
    }
  }

  @Override
  public Map<String, Object> overview() {
    return Map.of(
        "hospitals",
        shopMapper.selectCount(
            new com.baomidou.mybatisplus.core.conditions.query.QueryWrapper<com.hmdp.entity.Shop>()
                .eq("place_kind", "HOSPITAL")
                .eq("enabled", 1)),
        "doctors",
        doctorMapper.selectCount(null),
        "todayUv",
        redis.opsForHyperLogLog().size("petcare:uv:" + LocalDate.now()));
  }

  @Override
  public Map<String, Object> adminOverview(long user) {
    staffRoleService.requireAdmin(user);
    return Map.of(
        "appointments",
        appointmentMapper.selectCount(null),
        "booked",
        count("BOOKED"),
        "completed",
        count("COMPLETED"),
        "cancelled",
        count("CANCELLED"));
  }

  private int count(String status) {
    return appointmentMapper.selectCount(new QueryWrapper<Appointment>().eq("status", status));
  }
}
