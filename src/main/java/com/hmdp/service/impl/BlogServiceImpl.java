package com.hmdp.service.impl;

import cn.hutool.core.bean.BeanUtil;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.hmdp.dto.*;
import com.hmdp.entity.*;
import com.hmdp.mapper.*;
import com.hmdp.service.*;
import com.hmdp.utils.*;
import java.time.*;
import java.util.*;
import java.util.stream.Collectors;
import javax.annotation.Resource;
import org.redisson.api.*;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

/** 对照黑马点评BlogServiceImpl：保留笔记、点赞、推送结构；持久化SQL均通过Mapper。 */
@Service
public class BlogServiceImpl extends ServiceImpl<BlogMapper, Blog> implements IBlogService {
  @Resource private IUserService userService;
  @Resource private IShopService shopService;
  @Resource private IFollowService followService;
  @Resource private NoteLikeMapper noteLikeMapper;
  @Resource private StringRedisTemplate stringRedisTemplate;
  @Resource private TransactionTemplate transactionTemplate;
  @Resource private RedissonClient redissonClient;

  private void queryBlogUser(Blog blog) {
    User user = userService.getById(blog.getUserId());
    blog.setName(user == null ? "养宠用户" : user.getNickName());
    blog.setIcon(user == null ? "" : user.getIcon());
    UserDTO current = UserHolder.getUser();
    if (current != null)
      blog.setIsLike(noteLikeMapper.countByUser(blog.getId(), current.getId()) > 0);
  }

  @Override
  public Result queryHotBlog(Integer current) {
    AssertUtils.check(current > 0 && current <= 1000, "页码不正确");
    List<Blog> blogs =
        query().orderByDesc("liked").orderByDesc("id").page(new Page<>(current, 10)).getRecords();
    blogs.forEach(this::queryBlogUser);
    return Result.ok(blogs);
  }

  @Override
  public Result queryBlogById(Long id) {
    Blog blog = getById(id);
    if (blog == null) return Result.fail("就诊笔记不存在");
    queryBlogUser(blog);
    return Result.ok(blog);
  }

  @Override
  public Result likeBlog(Long id) {
    Long userId = UserHolder.getUser().getId();
    AssertUtils.check(getById(id) != null, "就诊笔记不存在");
    RLock lock = redissonClient.getLock("petcare:lock:note:" + id);
    lock.lock();
    try {
      // 事务先提交，再重建Redis投影；锁不能在数据库提交前释放。
      transactionTemplate.executeWithoutResult(
          status -> {
            if (noteLikeMapper.countByUser(id, userId) == 0) {
              noteLikeMapper.insertLike(id, userId, System.currentTimeMillis());
              update().setSql("liked = liked + 1").eq("id", id).update();
            } else {
              noteLikeMapper.deleteLike(id, userId);
              update().setSql("liked = liked - 1").eq("id", id).gt("liked", 0).update();
            }
          });
      rebuildLikeCache(id);
      return Result.ok();
    } finally {
      lock.unlock();
    }
  }

  private void rebuildLikeCache(Long blogId) {
    String rankedKey = RedisConstants.BLOG_LIKED_KEY + blogId,
        recentKey = "petcare:blog:recent:" + blogId;
    stringRedisTemplate.delete(Arrays.asList(rankedKey, recentKey));
    for (NoteLike like : noteLikeMapper.selectByBlog(blogId)) {
      String userId = like.getUserId().toString();
      stringRedisTemplate.opsForZSet().add(rankedKey, userId, like.getCreatedAt());
      stringRedisTemplate.opsForList().leftPush(recentKey, userId);
    }
    stringRedisTemplate.opsForList().trim(recentKey, 0, 19);
  }

  @Override
  public Result queryBlogLikes(Long id) {
    RLock lock = redissonClient.getLock("petcare:lock:note:" + id);
    lock.lock();
    Set<String> top5;
    try {
      rebuildLikeCache(id);
      top5 = stringRedisTemplate.opsForZSet().range(RedisConstants.BLOG_LIKED_KEY + id, 0, 4);
    } finally {
      lock.unlock();
    }
    if (top5 == null || top5.isEmpty()) return Result.ok(Collections.emptyList());
    List<String> ids = new ArrayList<>(top5);
    List<User> users = userService.listByIds(top5);
    users.sort(Comparator.comparingInt(user -> ids.indexOf(user.getId().toString())));
    return Result.ok(
        users.stream()
            .map(user -> BeanUtil.copyProperties(user, UserDTO.class))
            .collect(Collectors.toList()));
  }

  @Override
  public Result saveBlog(Blog blog) {
    AssertUtils.check(
        blog.getTitle() != null
            && !blog.getTitle().isBlank()
            && blog.getTitle().length() <= 100
            && blog.getContent() != null
            && !blog.getContent().isBlank()
            && blog.getContent().length() <= 2000,
        "请填写100字内标题和2000字内正文");
    AssertUtils.check(
        blog.getShopId() == null || shopService.getById(blog.getShopId()) != null, "请选择医院");
    blog.setId(null);
    blog.setUserId(UserHolder.getUser().getId());
    blog.setLiked(0);
    blog.setComments(0);
    blog.setCreateTime(LocalDateTime.now());
    blog.setUpdateTime(LocalDateTime.now());
    if (blog.getImages() == null) blog.setImages("");
    save(blog);
    for (Follow follow : followService.query().eq("follow_user_id", blog.getUserId()).list())
      stringRedisTemplate
          .opsForZSet()
          .add(
              RedisConstants.FEED_KEY + follow.getUserId(),
              blog.getId().toString(),
              System.currentTimeMillis());
    return Result.ok(blog.getId());
  }

  @Override
  public Result queryBlogOfFollow(Long max, Integer offset) {
    AssertUtils.check(max >= 0 && offset >= 0, "分页参数不正确");
    String key = RedisConstants.FEED_KEY + UserHolder.getUser().getId();
    if (!Boolean.TRUE.equals(stringRedisTemplate.hasKey(key)))
      for (Blog blog : baseMapper.selectFollowFeed(UserHolder.getUser().getId()))
        stringRedisTemplate
            .opsForZSet()
            .add(
                key,
                blog.getId().toString(),
                blog.getCreateTime().atZone(ZoneId.systemDefault()).toInstant().toEpochMilli());
    var tuples =
        stringRedisTemplate.opsForZSet().reverseRangeByScoreWithScores(key, 0, max, offset, 5);
    ScrollResult result = new ScrollResult();
    if (tuples == null || tuples.isEmpty()) {
      result.setList(Collections.emptyList());
      result.setMinTime(0L);
      result.setOffset(0);
      return Result.ok(result);
    }
    List<Long> ids = new ArrayList<>();
    long minTime = 0;
    int nextOffset = 0;
    for (var tuple : tuples) {
      ids.add(Long.valueOf(tuple.getValue()));
      long time = tuple.getScore().longValue();
      if (time == minTime) nextOffset++;
      else {
        minTime = time;
        nextOffset = 1;
      }
    }
    if (minTime == max) nextOffset += offset;
    List<Blog> blogs = listByIds(ids);
    blogs.sort(Comparator.comparingInt(blog -> ids.indexOf(blog.getId())));
    blogs.forEach(this::queryBlogUser);
    result.setList(blogs);
    result.setMinTime(minTime);
    result.setOffset(nextOffset);
    return Result.ok(result);
  }
}
