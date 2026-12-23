package com.hmdp.service.impl;

import static com.hmdp.utils.AssertUtils.check;

import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.hmdp.dto.ScheduleFormDTO;
import com.hmdp.entity.Schedule;
import com.hmdp.mapper.*;
import com.hmdp.service.*;
import java.time.*;
import java.util.*;
import javax.annotation.Resource;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.*;

@Service
public class ScheduleServiceImpl extends ServiceImpl<ScheduleMapper, Schedule>
    implements IScheduleService {
  @Resource private IStaffRoleService staffRoleService;
  @Resource private DoctorMapper doctorMapper;

  @Override
  public List<Map<String, Object>> schedules(long doctor) {
    LocalDateTime now = LocalDateTime.now();
    return baseMapper.selectAvailable(doctor, now, now.plusDays(8));
  }

  @Override
  @Transactional(isolation = Isolation.READ_COMMITTED)
  public void addSchedule(long user, ScheduleFormDTO input) {
    staffRoleService.requireAdmin(user);
    check(
        input != null
            && input.getDoctorId() != null
            && input.getStartTime() != null
            && input.getEndTime() != null
            && input.getCapacity() != null,
        "排班信息不完整");
    check(
        input.getStartTime().isAfter(LocalDateTime.now())
            && input.getStartTime().isBefore(input.getEndTime())
            && Duration.between(input.getStartTime(), input.getEndTime()).toHours() < 8
            && input.getCapacity() >= 1
            && input.getCapacity() <= 100,
        "排班时间或号源数量不正确");
    // 同一医生的排班变更串行执行，锁后用READ_COMMITTED读取最新的重叠区间。
    check(doctorMapper.selectForUpdate(input.getDoctorId()) != null, "医生不存在");
    check(
        baseMapper.countOverlaps(input.getDoctorId(), input.getStartTime(), input.getEndTime())
            == 0,
        "医生排班时段不能重叠");
    String type = input.getBookingType() == null ? "NORMAL" : input.getBookingType();
    check(Set.of("NORMAL", "EXPERT").contains(type), "排班类型无效");
    check(
        !"EXPERT".equals(type)
            || (input.getReleaseTime() != null
                && input.getReleaseTime().isBefore(input.getStartTime())),
        "专家放号时间必须早于开诊时间");
    save(
        new Schedule()
            .setBookingType(type)
            .setReleaseTime(input.getReleaseTime())
            .setClosedFlag(0)
            .setDoctorId(input.getDoctorId())
            .setStartTime(input.getStartTime())
            .setEndTime(input.getEndTime())
            .setCapacity(input.getCapacity())
            .setRemaining(input.getCapacity()));
  }
}
