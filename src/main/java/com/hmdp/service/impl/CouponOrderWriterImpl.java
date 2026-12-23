package com.hmdp.service.impl;

import com.hmdp.entity.VoucherOrder;
import com.hmdp.mapper.VoucherOrderMapper;
import com.hmdp.service.*;
import javax.annotation.Resource;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class CouponOrderWriterImpl implements ICouponOrderWriter {
  @Resource private VoucherOrderMapper voucherOrderMapper;
  @Resource private ISeckillVoucherService seckillVoucherService;

  @Override
  @Transactional
  public void persist(VoucherOrder order) {
    // 独立Bean确保@Transactional经过代理，Stream消费者只能在本方法提交后ACK。
    if (voucherOrderMapper.selectById(order.getId()) != null) return;
    boolean success =
        seckillVoucherService
            .update()
            .setSql("stock = stock - 1")
            .eq("voucher_id", order.getVoucherId())
            .gt("stock", 0)
            .update();
    if (!success) throw new IllegalArgumentException("数据库券库存不足，请核对活动库存");
    if (voucherOrderMapper.insert(order) != 1) throw new IllegalStateException("订单写入失败");
  }
}
