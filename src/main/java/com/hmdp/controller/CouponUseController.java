package com.hmdp.controller;

import com.hmdp.dto.*;
import com.hmdp.entity.*;
import com.hmdp.service.*;
import com.hmdp.utils.*;
import java.time.*;
import javax.annotation.Resource;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;

@RestController
public class CouponUseController {
  @Resource private IVoucherOrderService orders;
  @Resource private IVoucherService vouchers;
  @Resource private ISeckillVoucherService stock;
  @Resource private IStaffRoleService roles;

  @PostMapping("/staff/coupon-orders/{id}/redeem")
  @Transactional
  public Result redeem(@PathVariable long id) {
    StaffRole role = roles.requireStaff(UserHolder.getUser().getId());
    VoucherOrder order = orders.getById(id);
    AssertUtils.check(order != null, "券记录不存在");
    Voucher v = vouchers.getById(order.getVoucherId());
    AssertUtils.check(
        "ADMIN".equals(role.getRole()) || v.getShopId().equals(role.getHospitalId()), "只能核销本院体验券");
    var limit = stock.getById(v.getId());
    AssertUtils.check(limit == null || limit.getEndTime().isAfter(LocalDateTime.now()), "体验券已过期");
    boolean changed =
        orders
            .update()
            .set("status", 2)
            .set("use_time", LocalDateTime.now())
            .eq("id", id)
            .eq("status", 1)
            .update();
    AssertUtils.check(
        changed || Integer.valueOf(2).equals(orders.getById(id).getStatus()), "券状态不可核销");
    return Result.ok();
  }
}
