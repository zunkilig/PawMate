package com.hmdp.service.impl;

import static com.hmdp.utils.RedisConstants.*;

import cn.hutool.core.util.StrUtil;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.hmdp.dto.Result;
import com.hmdp.entity.Shop;
import com.hmdp.mapper.ShopMapper;
import com.hmdp.service.IShopService;
import com.hmdp.utils.CacheClient;
import com.hmdp.utils.SystemConstants;
import java.util.*;
import javax.annotation.Resource;
import org.springframework.data.geo.Distance;
import org.springframework.data.geo.GeoResult;
import org.springframework.data.geo.GeoResults;
import org.springframework.data.redis.connection.RedisGeoCommands;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.domain.geo.GeoReference;
import org.springframework.stereotype.Service;

/**
 * 服务实现类
 *
 * @author 虎哥
 * @since 2021-12-22
 */
@Service
public class ShopServiceImpl extends ServiceImpl<ShopMapper, Shop> implements IShopService {

  @Resource private StringRedisTemplate stringRedisTemplate;

  @Resource private CacheClient cacheClient;
  @Resource private com.hmdp.utils.ShopCache profileCache;
  @Resource private com.hmdp.mapper.CacheEventMapper cacheEvents;
  @Resource private org.springframework.transaction.support.TransactionTemplate tx;

  @Override
  public Result queryById(Long id) {
    // 解决缓存穿透
    Shop shop = profileCache.get(id);

    // 互斥锁解决缓存击穿
    // Shop shop = cacheClient
    //         .queryWithMutex(CACHE_SHOP_KEY, id, Shop.class, this::getById, CACHE_SHOP_TTL,
    // TimeUnit.MINUTES);

    // 逻辑过期解决缓存击穿
    // Shop shop = cacheClient
    //         .queryWithLogicalExpire(CACHE_SHOP_KEY, id, Shop.class, this::getById, 20L,
    // TimeUnit.SECONDS);

    if (shop == null) {
      return Result.fail("医院不存在！");
    }
    // 7.返回
    return Result.ok(shop);
  }

  @Override
  public Result update(Shop shop) {
    Long id = shop.getId();
    if (id == null) {
      return Result.fail("医院id不能为空");
    }
    // 1.更新数据库
    tx.executeWithoutResult(
        status -> {
          if (!updateById(shop)) throw new IllegalArgumentException("医院不存在");
          cacheEvents.insert(new com.hmdp.entity.CacheEvent().setShopId(id).setProcessed(0));
        });
    // 2.删除缓存
    profileCache.invalidate(id);
    try {
      stringRedisTemplate.delete(CACHE_SHOP_KEY + id);
    } catch (RuntimeException ignored) {
    }
    return Result.ok();
  }

  @Override
  public Result queryShopByType(Integer typeId, Integer current, Double x, Double y) {
    // 1.判断是否需要根据坐标查询
    if (x == null || y == null) {
      // 不需要坐标查询，按数据库查询
      Page<Shop> page =
          query()
              .eq("type_id", typeId)
              .eq("place_kind", "HOSPITAL")
              .eq("enabled", 1)
              .page(new Page<>(current, SystemConstants.DEFAULT_PAGE_SIZE));
      // 返回数据
      return Result.ok(page.getRecords());
    }

    // 2.计算分页参数
    int from = (current - 1) * SystemConstants.DEFAULT_PAGE_SIZE;
    int end = current * SystemConstants.DEFAULT_PAGE_SIZE;

    // 3.查询redis、按照距离排序、分页。结果：shopId、distance
    String key = SHOP_GEO_KEY + typeId;
    GeoResults<RedisGeoCommands.GeoLocation<String>> results =
        stringRedisTemplate
            .opsForGeo() // GEOSEARCH key BYLONLAT x y BYRADIUS 10 WITHDISTANCE
            .search(
                key,
                GeoReference.fromCoordinate(x, y),
                new Distance(5000),
                RedisGeoCommands.GeoSearchCommandArgs.newGeoSearchArgs()
                    .includeDistance()
                    .sortAscending()
                    .limit(end));
    // 4.解析出id
    if (results == null) {
      return Result.ok(Collections.emptyList());
    }
    List<GeoResult<RedisGeoCommands.GeoLocation<String>>> list = results.getContent();
    if (list.size() <= from) {
      // 没有下一页了，结束
      return Result.ok(Collections.emptyList());
    }
    // 4.1.截取 from ~ end的部分
    List<Long> ids = new ArrayList<>(list.size());
    Map<String, Distance> distanceMap = new HashMap<>(list.size());
    list.stream()
        .skip(from)
        .forEach(
            result -> {
              // 4.2.获取店铺id
              String shopIdStr = result.getContent().getName();
              ids.add(Long.valueOf(shopIdStr));
              // 4.3.获取距离
              Distance distance = result.getDistance();
              distanceMap.put(shopIdStr, distance);
            });
    // 5.根据id查询Shop
    String idStr = StrUtil.join(",", ids);
    List<Shop> shops = query().in("id", ids).eq("place_kind", "HOSPITAL").eq("enabled", 1).list();
    shops.sort(Comparator.comparingInt(shop -> ids.indexOf(shop.getId())));
    for (Shop shop : shops) {
      shop.setDistance(distanceMap.get(shop.getId().toString()).getValue());
    }
    // 6.返回
    return Result.ok(shops);
  }
}
