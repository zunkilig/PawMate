package com.hmdp.service.impl;

import static com.hmdp.utils.AssertUtils.check;

import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.hmdp.dto.PetFormDTO;
import com.hmdp.entity.Pet;
import com.hmdp.mapper.PetMapper;
import com.hmdp.service.IPetService;
import com.hmdp.utils.RedisIdWorker;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.*;
import javax.annotation.Resource;
import org.springframework.stereotype.Service;

@Service
public class PetServiceImpl extends ServiceImpl<PetMapper, Pet> implements IPetService {
  @Resource private RedisIdWorker redisIdWorker;

  @Override
  public List<Map<String, Object>> pets(long owner) {
    return baseMapper.selectMine(owner);
  }

  @Override
  public long savePet(Long id, long owner, PetFormDTO input) {
    // 1. 校验表单；owner 始终由 Controller 从登录态取得。
    check(
        input != null
            && input.getName() != null
            && !input.getName().isBlank()
            && input.getName().length() <= 40,
        "请填写40字以内的宠物名字");
    check(Arrays.asList("猫", "狗", "其他").contains(input.getSpecies()), "请选择猫、狗或其他");
    check(
        input.getBirthday() == null || !input.getBirthday().isAfter(LocalDate.now()), "出生日期不能在未来");
    check(
        input.getWeight() == null
            || (input.getWeight().signum() > 0
                && input.getWeight().compareTo(new BigDecimal("9999")) < 0),
        "体重不正确");
    check(input.getNotes() == null || input.getNotes().length() <= 512, "备注最多512字");
    check(input.getBreed() == null || input.getBreed().length() <= 64, "品种最多64字");
    check(input.getPersonality() == null || input.getPersonality().length() <= 120, "性格标签过长");
    check(
        input.getAvatar() == null
            || input.getAvatar().isEmpty()
            || input.getAvatar().matches("/uploads/[a-zA-Z0-9/._-]+"),
        "请使用已上传的宠物照片");
    // 2. 创建数据库实体，客户端不能覆盖主键、主人或创建时间。
    Pet pet =
        new Pet()
            .setId(id == null ? redisIdWorker.nextId("pet") : id)
            .setOwnerId(owner)
            .setName(input.getName().trim())
            .setSpecies(input.getSpecies())
            .setBreed(input.getBreed())
            .setBirthday(input.getBirthday())
            .setWeight(input.getWeight())
            .setNotes(input.getNotes())
            .setAvatar(input.getAvatar())
            .setPersonality(input.getPersonality());
    // 3. 自定义更新SQL同时校验owner_id，并支持清空可选字段。
    if (id == null) save(pet);
    else check(baseMapper.updateOwned(pet) == 1, "宠物不存在或不属于当前用户");
    return pet.getId();
  }
}
