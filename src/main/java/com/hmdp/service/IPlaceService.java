package com.hmdp.service;

import com.baomidou.mybatisplus.extension.service.IService;
import com.hmdp.dto.PlaceFormDTO;
import com.hmdp.entity.Shop;
import java.util.*;

public interface IPlaceService extends IService<Shop> {
  List<Map<String, Object>> adminList(long user);

  List<Map<String, Object>> nearby(
      String kind, Double x, Double y, int radius, String tag, int page);

  void index(Shop old, Shop now);

  long maintain(long user, PlaceFormDTO form);
}
