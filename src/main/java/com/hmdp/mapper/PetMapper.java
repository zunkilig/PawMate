package com.hmdp.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.hmdp.entity.Pet;
import java.util.*;
import org.apache.ibatis.annotations.Param;

public interface PetMapper extends BaseMapper<Pet> {
  List<Map<String, Object>> selectMine(@Param("ownerId") long ownerId);

  int updateOwned(@Param("pet") Pet pet);
}
