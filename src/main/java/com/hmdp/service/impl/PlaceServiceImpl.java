package com.hmdp.service.impl;

import static com.hmdp.utils.AssertUtils.check;

import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.hmdp.dto.PlaceFormDTO;
import com.hmdp.entity.*;
import com.hmdp.mapper.*;
import com.hmdp.service.*;
import com.hmdp.utils.ShopCache;
import java.util.*;
import java.util.stream.*;
import javax.annotation.Resource;
import org.springframework.data.geo.*;
import org.springframework.data.redis.connection.RedisGeoCommands;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.domain.geo.GeoReference;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class PlaceServiceImpl extends ServiceImpl<ShopMapper, Shop> implements IPlaceService {
  @Resource private ShopTagMapper tags;
  @Resource private CacheEventMapper repairs;
  @Resource private ShopCache shopCache;
  @Resource private IStaffRoleService roles;
  @Resource private StringRedisTemplate redis;

  public List<Map<String, Object>> adminList(long user) {
    roles.requireAdmin(user);
    Map<Long, List<String>> grouped = new HashMap<>();
    for (var t : tags.all())
      grouped
          .computeIfAbsent(((Number) t.get("shop_id")).longValue(), k -> new ArrayList<>())
          .add(t.get("tag").toString());
    List<Map<String, Object>> result = new ArrayList<>();
    for (Shop s : query().orderByAsc("id").last("LIMIT 300").list()) {
      Map<String, Object> row = cn.hutool.core.bean.BeanUtil.beanToMap(s);
      row.put("tags", grouped.getOrDefault(s.getId(), List.of()));
      result.add(row);
    }
    return result;
  }

  public void index(Shop old, Shop now) {
    if (old != null) {
      redis.opsForGeo().remove("paw:geo:" + old.getPlaceKind(), old.getId().toString());
      redis.opsForGeo().remove("petcare:shop:geo:" + old.getTypeId(), old.getId().toString());
    }
    if (now != null
        && Integer.valueOf(1).equals(now.getEnabled())
        && now.getX() != null
        && now.getY() != null) {
      redis
          .opsForGeo()
          .add(
              "paw:geo:" + now.getPlaceKind(),
              new Point(now.getX(), now.getY()),
              now.getId().toString());
      if ("HOSPITAL".equals(now.getPlaceKind()))
        redis
            .opsForGeo()
            .add(
                "petcare:shop:geo:" + now.getTypeId(),
                new Point(now.getX(), now.getY()),
                now.getId().toString());
    }
  }

  public List<Map<String, Object>> nearby(
      String kind, Double x, Double y, int radius, String tag, int page) {
    check(Set.of("HOSPITAL", "GROOMING", "PARK", "BOARDING", "CAFE").contains(kind), "场所类型无效");
    check(page > 0 && page <= 1000 && radius >= 100 && radius <= 20000, "距离或页码无效");
    check((x == null) == (y == null), "请同时提供经纬度");
    Map<Long, Double> distances = new LinkedHashMap<>();
    List<Shop> candidates;
    if (x != null) {
      check(
          Double.isFinite(x) && Double.isFinite(y) && x >= -180 && x <= 180 && y >= -85 && y <= 85,
          "坐标无效");
      GeoResults<RedisGeoCommands.GeoLocation<String>> found =
          redis
              .opsForGeo()
              .search(
                  "paw:geo:" + kind,
                  GeoReference.fromCoordinate(x, y),
                  new Distance(radius),
                  RedisGeoCommands.GeoSearchCommandArgs.newGeoSearchArgs()
                      .includeDistance()
                      .sortAscending());
      if (found != null)
        for (var item : found)
          distances.put(Long.valueOf(item.getContent().getName()), item.getDistance().getValue());
      if (distances.isEmpty()) return List.of();
      candidates = listByIds(distances.keySet());
      candidates.sort(Comparator.comparingDouble(s -> distances.get(s.getId())));
    } else candidates = query().eq("place_kind", kind).eq("enabled", 1).orderByAsc("id").list();
    Map<Long, List<String>> tagMap = new HashMap<>();
    for (var t : tags.all())
      tagMap
          .computeIfAbsent(((Number) t.get("shop_id")).longValue(), k -> new ArrayList<>())
          .add(t.get("tag").toString());
    return candidates.stream()
        .filter(s -> kind.equals(s.getPlaceKind()) && Integer.valueOf(1).equals(s.getEnabled()))
        .filter(
            s ->
                tag == null
                    || tag.isBlank()
                    || tagMap.getOrDefault(s.getId(), List.of()).contains(tag))
        .skip((page - 1L) * 10)
        .limit(10)
        .map(
            s -> {
              Map<String, Object> out = new LinkedHashMap<>();
              out.put("id", s.getId().toString());
              out.put("name", s.getName());
              out.put("placeKind", s.getPlaceKind());
              out.put("address", s.getAddress());
              out.put("x", s.getX());
              out.put("y", s.getY());
              out.put("tags", tagMap.getOrDefault(s.getId(), List.of()));
              out.put("openHours", s.getOpenHours());
              out.put("avgPrice", s.getAvgPrice());
              out.put("distance", distances.get(s.getId()));
              return out;
            })
        .collect(Collectors.toList());
  }

  @Transactional
  public long maintain(long user, PlaceFormDTO f) {
    roles.requireAdmin(user);
    check(f != null && f.getPlace() != null, "请输入场所");
    Shop s = f.getPlace();
    check(
        s.getName() != null
            && !s.getName().isBlank()
            && s.getName().length() <= 128
            && s.getTypeId() != null,
        "名称或类型无效");
    check(
        s.getPlaceKind() != null
            && Set.of("HOSPITAL", "GROOMING", "PARK", "BOARDING", "CAFE")
                .contains(s.getPlaceKind()),
        "场所类型无效");
    check(
        s.getX() != null
            && s.getY() != null
            && Double.isFinite(s.getX())
            && Double.isFinite(s.getY())
            && s.getX() >= -180
            && s.getX() <= 180
            && s.getY() >= -85
            && s.getY() <= 85,
        "坐标无效");
    Shop old = s.getId() == null ? null : getById(s.getId());
    check(s.getId() == null || old != null, "场所不存在");
    check(old == null || Objects.equals(old.getPlaceKind(), s.getPlaceKind()), "已有场所不能变更大类，请新建场所");
    s.setEnabled(s.getEnabled() == null ? 1 : s.getEnabled());
    check(s.getEnabled() == 0 || s.getEnabled() == 1, "营业状态无效");
    saveOrUpdate(s);
    shopCache.newId(s.getId());
    repairs.insert(new CacheEvent().setShopId(s.getId()).setProcessed(0));
    tags.clear(s.getId());
    if (f.getTags() != null)
      for (String t : new HashSet<>(f.getTags())) {
        check(t != null && !t.isBlank() && t.length() <= 40, "标签过长");
        tags.add(s.getId(), t);
      }
    org.springframework.transaction.support.TransactionSynchronizationManager
        .registerSynchronization(
            new org.springframework.transaction.support.TransactionSynchronization() {
              public void afterCommit() {
                shopCache.invalidate(s.getId());
                try {
                  index(old, s);
                  redis.delete("petcare:cache:shop:" + s.getId());
                } catch (Exception ignored) {
                }
              }
            });
    return s.getId();
  }
}
