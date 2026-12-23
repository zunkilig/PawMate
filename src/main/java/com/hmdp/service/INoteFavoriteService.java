package com.hmdp.service;

import com.baomidou.mybatisplus.extension.service.IService;
import com.hmdp.entity.*;
import java.util.*;

public interface INoteFavoriteService extends IService<NoteFavorite> {
  void favorite(long user, long blog, boolean on);

  List<Blog> mine(long user);

  long comment(long user, long blog, String text);

  List<Map<String, Object>> comments(long blog);
}
