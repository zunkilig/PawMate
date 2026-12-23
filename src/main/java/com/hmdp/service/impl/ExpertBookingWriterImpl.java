package com.hmdp.service.impl;

import static com.hmdp.utils.AssertUtils.check;

import com.hmdp.entity.*;
import com.hmdp.mapper.*;
import com.hmdp.service.*;
import com.hmdp.utils.PawAccess;
import java.time.*;
import javax.annotation.Resource;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class ExpertBookingWriterImpl implements IExpertBookingWriter {
  @Resource private ScheduleMapper schedules;
  @Resource private AppointmentMapper appointments;
  @Resource private PawAccess access;
  @Resource private INotificationService notices;

  @Transactional(isolation = org.springframework.transaction.annotation.Isolation.READ_COMMITTED)
  public void persist(long request, long user, long pet, long schedule, String reason) {
    if (appointments.selectById(request) != null) return;
    access.pet(user, pet);
    Schedule s = schedules.selectForUpdate(schedule);
    check(
        s != null
            && "EXPERT".equals(s.getBookingType())
            && s.getClosedFlag() == 0
            && s.getStartTime().isAfter(LocalDateTime.now()),
        "专家排班已关闭");
    check(
        appointments.selectCount(
                new com.baomidou.mybatisplus.core.conditions.query.QueryWrapper<Appointment>()
                    .eq("pet_id", pet)
                    .eq("schedule_id", schedule)
                    .eq("active_flag", 1))
            == 0,
        "该宠物已预约");
    check(schedules.decreaseStock(schedule) == 1, "号源不足，请核对批次");
    Appointment a =
        new Appointment()
            .setId(request)
            .setUserId(user)
            .setPetId(pet)
            .setScheduleId(schedule)
            .setReason(reason)
            .setStatus("BOOKED")
            .setActiveFlag(1);
    check(appointments.insert(a) == 1, "预约未保存");
    notices.send(user, "book:" + request, "专家预约已确认", "预约已创建，请在我的预约查看时段。");
  }
}
