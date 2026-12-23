package com.hmdp.controller;

import cn.hutool.core.util.StrUtil;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.hmdp.dto.Result;
import com.hmdp.entity.Shop;
import com.hmdp.service.*;
import com.hmdp.utils.*;
import javax.servlet.http.*;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping({"/shop", "/hospitals"})
public class ShopController {
  private final IShopService shops;
  @javax.annotation.Resource private IPlaceService places;
  private final AdminGuard admin;
  private final IStatisticsService visits;

  public ShopController(IShopService s, AdminGuard a, IStatisticsService v) {
    shops = s;
    admin = a;
    visits = v;
  }

  @GetMapping("/{id}")
  public Result detail(@PathVariable Long id, HttpServletRequest q, HttpServletResponse p) {
    Result r = shops.queryById(id);
    if (Boolean.TRUE.equals(r.getSuccess())) {
      Shop existing = (Shop) r.getData();
      if (!"HOSPITAL".equals(existing.getPlaceKind())
          || !Integer.valueOf(1).equals(existing.getEnabled())) return Result.fail("医院不存在或已下架");
    }
    if (Boolean.TRUE.equals(r.getSuccess())) visits.visit(id, q, p);
    return r;
  }

  @PostMapping
  public Result create(@RequestBody Shop h) {
    admin.requireAdmin();
    AssertUtils.check(
        h.getName() != null && !h.getName().isBlank() && h.getTypeId() != null, "请填写医院名称和类型");
    h.setId(null);
    h.setPlaceKind("HOSPITAL");
    com.hmdp.dto.PlaceFormDTO f = new com.hmdp.dto.PlaceFormDTO();
    f.setPlace(h);
    places.maintain(com.hmdp.utils.UserHolder.getUser().getId(), f);
    return Result.ok(h.getId());
  }

  @PutMapping
  public Result update(@RequestBody Shop h) {
    admin.requireAdmin();
    return shops.update(h);
  }

  @GetMapping("/of/type")
  public Result nearby(
      @RequestParam Integer typeId,
      @RequestParam(defaultValue = "1") Integer current,
      @RequestParam(required = false) Double x,
      @RequestParam(required = false) Double y) {
    AssertUtils.check(current > 0 && current <= 1000, "页码不正确");
    AssertUtils.check((x == null) == (y == null), "经纬度需要同时提供");
    if (x != null)
      AssertUtils.check(
          Double.isFinite(x)
              && Double.isFinite(y)
              && x >= -180
              && x <= 180
              && y >= -85.05
              && y <= 85.05,
          "经纬度超出范围");
    return shops.queryShopByType(typeId, current, x, y);
  }

  @GetMapping("/of/name")
  public Result search(
      @RequestParam(required = false) String name,
      @RequestParam(defaultValue = "1") Integer current) {
    AssertUtils.check(current > 0 && current <= 1000, "页码不正确");
    return Result.ok(
        shops
            .query()
            .eq("place_kind", "HOSPITAL")
            .eq("enabled", 1)
            .like(StrUtil.isNotBlank(name), "name", name)
            .page(new Page<>(current, 10))
            .getRecords());
  }
}
