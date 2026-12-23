package com.hmdp.controller;

import com.hmdp.dto.Result;
import com.hmdp.service.IVoucherOrderService;
import javax.annotation.Resource;
import org.springframework.web.bind.annotation.*;

/** 保留点评原控制器，领券记录和处理状态也统一放在这里。 */
@RestController
@RequestMapping({"/voucher-order", "/coupon-orders"})
public class VoucherOrderController {
  @Resource private IVoucherOrderService voucherOrderService;

  @PostMapping("seckill/{id}")
  public Result seckillVoucher(@PathVariable("id") Long voucherId) {
    return voucherOrderService.seckillVoucher(voucherId);
  }

  @GetMapping
  public Result mine() {
    return voucherOrderService.queryMyOrders();
  }

  @GetMapping("/{id}/status")
  public Result status(@PathVariable Long id) {
    return voucherOrderService.queryOrderStatus(id);
  }
}
