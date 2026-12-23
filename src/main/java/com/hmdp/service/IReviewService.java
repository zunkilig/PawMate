package com.hmdp.service;

import com.baomidou.mybatisplus.extension.service.IService;
import com.hmdp.dto.ReviewFormDTO;
import com.hmdp.entity.*;
import java.util.*;

public interface IReviewService extends IService<Review> {
  void reply(long user, long review, String content);

  long create(long user, long appointment, ReviewFormDTO input);

  List<Map<String, Object>> publicList(Long doctor);
}
