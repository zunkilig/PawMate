package com.hmdp.service.impl;

import static com.hmdp.utils.AssertUtils.check;

import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.hmdp.dto.MedicalRecordFormDTO;
import com.hmdp.entity.*;
import com.hmdp.mapper.*;
import com.hmdp.service.*;
import java.util.*;
import javax.annotation.Resource;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
public class MedicalRecordServiceImpl extends ServiceImpl<MedicalRecordMapper, MedicalRecord>
    implements IMedicalRecordService {
  @Resource private IStaffRoleService staffRoleService;
  @Resource private AppointmentMapper appointmentMapper;
  @Resource private ScheduleMapper scheduleMapper;

  @Override
  @Transactional
  public void complete(long user, long id, MedicalRecordFormDTO input) {
    StaffRole role = staffRoleService.requireStaff(user);
    check(
        input != null
            && input.getDiagnosis() != null
            && !input.getDiagnosis().isBlank()
            && input.getDiagnosis().length() <= 2000,
        "请填写2000字以内的诊疗记录");
    check(input.getAdvice() == null || input.getAdvice().length() <= 2000, "医嘱最多2000字");
    check(input.getDrugNotes() == null || input.getDrugNotes().length() <= 1000, "用药记录最多1000字");
    check(input.getCheckNotes() == null || input.getCheckNotes().length() <= 1000, "检查记录最多1000字");
    Appointment appointment = appointmentMapper.selectForUpdate(id);
    check(appointment != null, "预约不存在");
    Schedule schedule = scheduleMapper.selectById(appointment.getScheduleId());
    if ("DOCTOR".equals(role.getRole()) && !schedule.getDoctorId().equals(role.getDoctorId()))
      throw new ResponseStatusException(HttpStatus.FORBIDDEN, "只能接诊自己的预约");
    if ("COMPLETED".equals(appointment.getStatus())) return;
    check("BOOKED".equals(appointment.getStatus()), "已取消的预约不能接诊");
    save(
        new MedicalRecord()
            .setAppointmentId(id)
            .setDoctorId(schedule.getDoctorId())
            .setOperatorId(user)
            .setDiagnosis(input.getDiagnosis())
            .setAdvice(input.getAdvice())
            .setDrugNotes(input.getDrugNotes())
            .setCheckNotes(input.getCheckNotes()));
    appointmentMapper.complete(id);
  }

  @Override
  public List<Map<String, Object>> records(long owner) {
    return baseMapper.selectMine(owner);
  }
}
