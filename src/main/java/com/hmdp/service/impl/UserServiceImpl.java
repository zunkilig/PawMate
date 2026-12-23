package com.hmdp.service.impl;

import static com.hmdp.utils.RedisConstants.*;

import cn.hutool.core.bean.BeanUtil;
import cn.hutool.core.bean.copier.CopyOptions;
import cn.hutool.core.util.RandomUtil;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.hmdp.dto.*;
import com.hmdp.entity.User;
import com.hmdp.mapper.UserMapper;
import com.hmdp.service.IUserService;
import com.hmdp.utils.*;
import java.time.*;
import java.time.format.DateTimeFormatter;
import java.util.*;
import java.util.concurrent.TimeUnit;
import javax.annotation.Resource;
import javax.servlet.http.HttpSession;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.data.redis.connection.BitFieldSubCommands;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.stereotype.Service;

@Service
public class UserServiceImpl extends ServiceImpl<UserMapper, User> implements IUserService {
  @Resource private StringRedisTemplate stringRedisTemplate;

  @Value("${petcare.demo-sms:false}")
  private boolean demo;

  public Result sendCode(String phone, HttpSession session) {
    if (RegexUtils.isPhoneInvalid(phone)) return Result.fail("手机号格式错误");
    if (!demo) return Result.fail("尚未接入短信服务，请配置真实短信提供方；演示模式仅用于本地");
    if (!Boolean.TRUE.equals(
        stringRedisTemplate
            .opsForValue()
            .setIfAbsent("petcare:sms:cooldown:" + phone, "1", 60, TimeUnit.SECONDS)))
      return Result.fail("验证码发送过于频繁，请60秒后重试");
    String code = RandomUtil.randomNumbers(6);
    stringRedisTemplate.opsForValue().set(LOGIN_CODE_KEY + phone, code, 2, TimeUnit.MINUTES);
    return Result.ok(Map.of("demoCode", code, "message", "本地演示验证码，不会发送真实短信"));
  }

  public Result login(LoginFormDTO form, HttpSession session) {
    if (form == null || RegexUtils.isPhoneInvalid(form.getPhone()) || form.getCode() == null)
      return Result.fail("手机号或验证码不正确");
    String phone = form.getPhone(), attempt = "petcare:login-attempt:" + phone;
    Long n = stringRedisTemplate.opsForValue().increment(attempt);
    if (n != null && n == 1) stringRedisTemplate.expire(attempt, 5, TimeUnit.MINUTES);
    if (n != null && n > 10) return Result.fail("尝试过于频繁，请5分钟后重试");
    Long accepted =
        stringRedisTemplate.execute(
            new DefaultRedisScript<>(
                "if redis.call('GET',KEYS[1])==ARGV[1] then redis.call('DEL',KEYS[1]);return 1 else"
                    + " return 0 end",
                Long.class),
            Collections.singletonList(LOGIN_CODE_KEY + phone),
            form.getCode());
    if (!Long.valueOf(1).equals(accepted)) return Result.fail("验证码错误或已使用");
    stringRedisTemplate.delete(attempt);
    User user = query().eq("phone", phone).one();
    if (user == null) {
      user = new User();
      user.setPhone(phone);
      user.setNickName("铲屎官_" + RandomUtil.randomString(6));
      try {
        save(user);
      } catch (DuplicateKeyException e) {
        user = query().eq("phone", phone).one();
      }
    }
    String token = UUID.randomUUID().toString().replace("-", "");
    Map<String, Object> map =
        BeanUtil.beanToMap(
            BeanUtil.copyProperties(user, UserDTO.class),
            new HashMap<>(),
            CopyOptions.create()
                .setIgnoreNullValue(true)
                .setFieldValueEditor((k, v) -> v.toString()));
    stringRedisTemplate.opsForHash().putAll(LOGIN_USER_KEY + token, map);
    stringRedisTemplate.expire(LOGIN_USER_KEY + token, LOGIN_USER_TTL, TimeUnit.MINUTES);
    return Result.ok(token);
  }

  public Result sign() {
    LocalDate d = LocalDate.now();
    stringRedisTemplate
        .opsForValue()
        .setBit(
            USER_SIGN_KEY
                + UserHolder.getUser().getId()
                + d.format(DateTimeFormatter.ofPattern(":yyyyMM")),
            d.getDayOfMonth() - 1,
            true);
    return Result.ok();
  }

  public Result signCount() {
    LocalDate d = LocalDate.now();
    var bits =
        stringRedisTemplate
            .opsForValue()
            .bitField(
                USER_SIGN_KEY
                    + UserHolder.getUser().getId()
                    + d.format(DateTimeFormatter.ofPattern(":yyyyMM")),
                BitFieldSubCommands.create()
                    .get(BitFieldSubCommands.BitFieldType.unsigned(d.getDayOfMonth()))
                    .valueAt(0));
    long value = bits == null || bits.isEmpty() || bits.get(0) == null ? 0 : bits.get(0);
    int count = 0;
    while ((value & 1) == 1) {
      count++;
      value >>>= 1;
    }
    return Result.ok(count);
  }
}
