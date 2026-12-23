package com.hmdp.entity;

import com.baomidou.mybatisplus.annotation.*;
import lombok.Data;
import lombok.experimental.Accessors;

@Data
@Accessors(chain = true)
@TableName("tb_shop_tag")
public class ShopTag {
  // 复合主键(shop_id, tag)，由ShopTagMapper的显式SQL维护。
  private Long shopId;
  private String tag;
}
