package com.hmdp.service;

import com.hmdp.dto.*;
import com.hmdp.entity.*;
import java.util.*;

/** 持久化优惠券订单。 */
public interface ICouponOrderWriter {
  void persist(VoucherOrder order);
}
