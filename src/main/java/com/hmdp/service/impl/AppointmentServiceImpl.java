package com.hmdp.service.impl;

import static com.hmdp.utils.AssertUtils.check;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.hmdp.dto.AppointmentFormDTO;
import com.hmdp.entity.*;
import com.hmdp.mapper.*;
import com.hmdp.service.*;
import com.hmdp.utils.RedisIdWorker;
import java.time.LocalDateTime;
import java.util.*;
import javax.annotation.Resource;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.*;

@Service
public class AppointmentServiceImpl extends ServiceImpl<AppointmentMapper, Appointment>
    implements IAppointmentService {
  @Resource private PetMapper petMapper;
  @Resource private ScheduleMapper scheduleMapper;
  @Resource private RedisIdWorker redisIdWorker;
  @Resource private IStaffRoleService staffRoleService;
  @Resource private SlotEventMapper events;
  @Resource private INotificationService notices;

  @Override
  @Transactional(isolation = Isolation.READ_COMMITTED)
  public long book(long user, AppointmentFormDTO input) {
    // 与点评创建订单类似：先校验身份和状态，再条件扣减，最后保存记录。
    check(input != null && input.getPetId() != null && input.getScheduleId() != null, "请选择宠物和预约时段");
    check(
        input.getReason() != null
            && !input.getReason().isBlank()
            && input.getReason().length() <= 512,
        "请填写512字以内的就诊需求");
    check(
        petMapper.selectCount(
                new QueryWrapper<Pet>().eq("id", input.getPetId()).eq("owner_id", user))
            == 1,
        "宠物不存在或不属于当前用户");
    Schedule schedule = scheduleMapper.selectForUpdate(input.getScheduleId());
    check(schedule != null && schedule.getClosedFlag() == 0, "排班不存在或已停诊");
    check("NORMAL".equals(schedule.getBookingType()), "专家号请通过限时放号入口申请");
    check(schedule.getStartTime().isAfter(LocalDateTime.now()), "该时段已开始，请选择其他时段");
    check(
        query()
                .eq("pet_id", input.getPetId())
                .eq("schedule_id", input.getScheduleId())
                .eq("active_flag", 1)
                .count()
            == 0,
        "该宠物已经预约此时段");
    check(scheduleMapper.decreaseStock(schedule.getId()) == 1, "该时段已约满");
    Appointment appointment =
        new Appointment()
            .setId(redisIdWorker.nextId("appointment"))
            .setUserId(user)
            .setPetId(input.getPetId())
            .setScheduleId(schedule.getId())
            .setReason(input.getReason().trim())
            .setStatus("BOOKED")
            .setActiveFlag(1);
    check(save(appointment), "预约保存失败");
    return appointment.getId();
  }

  @Override
  @Transactional
  public void cancel(long user, long id) {
    Appointment appointment = baseMapper.selectOwnedForUpdate(id, user);
    check(appointment != null, "预约不存在或不属于当前用户");
    if ("CANCELLED".equals(appointment.getStatus())) return;
    check("BOOKED".equals(appointment.getStatus()), "已完成接诊的预约不能取消");
    Schedule schedule = scheduleMapper.selectById(appointment.getScheduleId());
    check(schedule.getStartTime().isAfter(LocalDateTime.now()), "开诊后请联系医院处理取消");
    baseMapper.cancelOwned(id);
    check(scheduleMapper.restoreStock(appointment.getScheduleId()) == 1, "号源异常，取消已回滚");
    if ("EXPERT".equals(schedule.getBookingType()))
      events.insert(
          new com.hmdp.entity.SlotEvent()
              .setAppointmentId(id)
              .setScheduleId(schedule.getId())
              .setPetId(appointment.getPetId())
              .setProcessed(0));
    notices.send(user, "cancel:" + id, "预约已取消", "号源已释放，可重新选择合适的时段。");
  }

  @Override
  public List<Map<String, Object>> appointments(long user) {
    return baseMapper.selectMine(user);
  }

  @Override
  public List<Map<String, Object>> staffAppointments(long user) {
    StaffRole role = staffRoleService.requireStaff(user);
    return baseMapper.selectForStaff("DOCTOR".equals(role.getRole()) ? role.getDoctorId() : null);
  }
}
