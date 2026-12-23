package com.hmdp.service;

import com.hmdp.dto.*;
import com.hmdp.entity.*;
import java.util.*;

/** 业务接口，命名与黑马点评 IShopService 保持一致。 */
public interface ICouponOrderWriter {
  void persist(VoucherOrder order);
}
