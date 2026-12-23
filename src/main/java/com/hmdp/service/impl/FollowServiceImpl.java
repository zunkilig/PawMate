package com.hmdp.service.impl;

import cn.hutool.core.bean.BeanUtil;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.hmdp.dto.*;
import com.hmdp.entity.Follow;
import com.hmdp.mapper.FollowMapper;
import com.hmdp.service.*;
import com.hmdp.utils.AssertUtils;
import com.hmdp.utils.UserHolder;
import java.util.*;
import java.util.stream.Collectors;
import javax.annotation.Resource;
import org.redisson.api.*;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;

@Service
public class FollowServiceImpl extends ServiceImpl<FollowMapper, Follow> implements IFollowService {
  @Resource private StringRedisTemplate redis;
  @Resource private IUserService users;
  @Resource private RedissonClient redisson;

  public Result follow(Long target, Boolean follow) {
    long user = UserHolder.getUser().getId();
    AssertUtils.check(target != user && users.getById(target) != null, "不能关注自己或不存在的用户");
    RLock lock = redisson.getLock("petcare:lock:follow:" + user);
    lock.lock();
    try {
      var q =
          new com.baomidou.mybatisplus.core.conditions.query.QueryWrapper<Follow>()
              .eq("user_id", user)
              .eq("follow_user_id", target);
      if (Boolean.TRUE.equals(follow)) {
        if (count(q) == 0) {
          Follow f = new Follow();
          f.setUserId(user);
          f.setFollowUserId(target);
          save(f);
        }
        redis.opsForSet().add("petcare:follows:" + user, target.toString());
      } else {
        remove(q);
        redis.opsForSet().remove("petcare:follows:" + user, target.toString());
      }
      return Result.ok();
    } finally {
      lock.unlock();
    }
  }

  public Result isFollow(Long target) {
    return Result.ok(
        query().eq("user_id", UserHolder.getUser().getId()).eq("follow_user_id", target).count()
            > 0);
  }

  private String warm(Long user) {
    String key = "petcare:follows:" + user;
    redis.delete(key);
    var ids =
        query().eq("user_id", user).list().stream()
            .map(f -> f.getFollowUserId().toString())
            .toArray(String[]::new);
    if (ids.length > 0) redis.opsForSet().add(key, ids);
    return key;
  }

  public Result followCommons(Long target) {
    var common = redis.opsForSet().intersect(warm(UserHolder.getUser().getId()), warm(target));
    if (common == null || common.isEmpty()) return Result.ok(Collections.emptyList());
    return Result.ok(
        users.listByIds(common).stream()
            .map(u -> BeanUtil.copyProperties(u, UserDTO.class))
            .collect(Collectors.toList()));
  }
}
