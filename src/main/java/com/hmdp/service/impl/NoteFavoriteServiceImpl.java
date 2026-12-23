package com.hmdp.service.impl;

import static com.hmdp.utils.AssertUtils.check;

import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.hmdp.entity.*;
import com.hmdp.mapper.*;
import com.hmdp.service.*;
import com.hmdp.utils.*;
import java.time.*;
import java.util.*;
import javax.annotation.Resource;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class NoteFavoriteServiceImpl extends ServiceImpl<NoteFavoriteMapper, NoteFavorite>
    implements INoteFavoriteService {
  @Resource private BlogMapper blogs;
  @Resource private BlogCommentsMapper comments;
  @Resource private INotificationService notices;
  @Resource private UserMapper users;

  public void favorite(long user, long blog, boolean on) {
    check(blogs.selectById(blog) != null, "笔记不存在");
    if (on) {
      try {
        save(new NoteFavorite().setUserId(user).setBlogId(blog));
      } catch (org.springframework.dao.DuplicateKeyException ignored) {
      }
    } else
      remove(
          new com.baomidou.mybatisplus.core.conditions.query.QueryWrapper<NoteFavorite>()
              .eq("user_id", user)
              .eq("blog_id", blog));
  }

  public List<Blog> mine(long user) {
    List<NoteFavorite> f = query().eq("user_id", user).list();
    if (f.isEmpty()) return List.of();
    return blogs.selectBatchIds(
        f.stream().map(NoteFavorite::getBlogId).collect(java.util.stream.Collectors.toList()));
  }

  @Transactional
  public long comment(long user, long blog, String text) {
    Blog b = blogs.selectById(blog);
    check(b != null && text != null && !text.isBlank() && text.length() <= 255, "评论不能为空且最多255字");
    BlogComments c =
        new BlogComments()
            .setBlogId(blog)
            .setUserId(user)
            .setParentId(0L)
            .setAnswerId(0L)
            .setContent(text)
            .setLiked(0)
            .setStatus(false);
    comments.insert(c);
    if (b.getUserId() != user)
      notices.send(b.getUserId(), "comment:" + c.getId(), "收到新的评论", "有人回复了您的养宠笔记，请到宠友圈查看。");
    return c.getId();
  }

  public List<Map<String, Object>> comments(long blog) {
    List<Map<String, Object>> out = new ArrayList<>();
    for (BlogComments c :
        comments.selectList(
            new com.baomidou.mybatisplus.core.conditions.query.QueryWrapper<BlogComments>()
                .eq("blog_id", blog)
                .eq("status", false)
                .orderByDesc("id")
                .last("LIMIT 100"))) {
      User u = users.selectById(c.getUserId());
      out.add(
          Map.of(
              "id",
              c.getId().toString(),
              "name",
              u == null ? "宠友" : u.getNickName(),
              "content",
              c.getContent()));
    }
    return out;
  }
}
