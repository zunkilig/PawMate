package com.hmdp.controller;

import com.hmdp.dto.Result;
import com.hmdp.entity.Voucher;
import com.hmdp.service.*;
import com.hmdp.utils.AdminGuard;
import com.hmdp.utils.AssertUtils;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping({"/voucher", "/care-coupons"})
public class VoucherController {
  private final IVoucherService vouchers;
  private final AdminGuard admin;

  public VoucherController(IVoucherService v, AdminGuard a) {
    vouchers = v;
    admin = a;
  }

  private void validate(Voucher v) {
    AssertUtils.check(
        v.getShopId() != null
            && v.getTitle() != null
            && !v.getTitle().isBlank()
            && v.getPayValue() != null
            && v.getPayValue() >= 0
            && v.getActualValue() != null
            && v.getActualValue() > 0,
        "体验券信息不完整");
    v.setId(null);
    v.setStatus(1);
  }

  @PostMapping("/seckill")
  public Result seckill(@RequestBody Voucher v) {
    admin.requireAdmin();
    validate(v);
    AssertUtils.check(
        v.getStock() != null
            && v.getStock() > 0
            && v.getBeginTime() != null
            && v.getEndTime() != null
            && v.getBeginTime().isBefore(v.getEndTime()),
        "库存和活动起止时间不正确");
    v.setType(1);
    vouchers.addSeckillVoucher(v);
    return Result.ok(v.getId());
  }

  @PostMapping
  public Result add(@RequestBody Voucher v) {
    admin.requireAdmin();
    validate(v);
    v.setType(0);
    vouchers.save(v);
    return Result.ok(v.getId());
  }

  @GetMapping("/list/{shopId}")
  public Result list(@PathVariable Long shopId) {
    return vouchers.queryVoucherOfShop(shopId);
  }
}
