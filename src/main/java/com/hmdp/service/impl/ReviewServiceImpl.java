package com.hmdp.service.impl;

import static com.hmdp.utils.AssertUtils.check;

import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.hmdp.dto.ReviewFormDTO;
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
public class ReviewServiceImpl extends ServiceImpl<ReviewMapper, Review> implements IReviewService {
  @Resource private IStaffRoleService roles;

  public void reply(long user, long review, String content) {
    Review r = getById(review);
    StaffRole role = roles.requireStaff(user);
    check(
        r != null
            && "DOCTOR".equals(role.getRole())
            && Objects.equals(role.getDoctorId(), r.getDoctorId()),
        "只能回复本人就诊评价");
    check(content != null && !content.isBlank() && content.length() <= 1000, "回复最多1000字");
    r.setReply(content.trim());
    updateById(r);
  }

  @Resource private AppointmentMapper appointments;
  @Resource private ScheduleMapper schedules;
  @Resource private DoctorMapper doctors;
  @Resource private MedicalRecordMapper records;

  @Transactional
  public long create(long user, long id, ReviewFormDTO in) {
    check(in != null, "请填写评价");
    for (Integer v : Arrays.asList(in.getCommunication(), in.getWaiting(), in.getFriendliness()))
      check(v != null && v >= 1 && v <= 5, "评分范围为1到5");
    check(
        in.getContent() != null && !in.getContent().isBlank() && in.getContent().length() <= 2000,
        "请填写2000字内评价");
    Appointment a = appointments.selectOwnedForUpdate(id, user);
    check(
        a != null && "COMPLETED".equals(a.getStatus()) && records.selectById(id) != null,
        "仅本人已完成接诊的预约可以评价");
    check(query().eq("appointment_id", id).count() == 0, "该预约已评价");
    Schedule s = schedules.selectById(a.getScheduleId());
    Doctor d = doctors.selectById(s.getDoctorId());
    Review r =
        new Review()
            .setAppointmentId(id)
            .setUserId(user)
            .setDoctorId(d.getId())
            .setHospitalId(d.getHospitalId())
            .setCommunication(in.getCommunication())
            .setWaiting(in.getWaiting())
            .setFriendliness(in.getFriendliness())
            .setContent(in.getContent().trim());
    save(r);
    return r.getId();
  }

  public List<Map<String, Object>> publicList(Long doctor) {
    return baseMapper.publicList(doctor);
  }
}
