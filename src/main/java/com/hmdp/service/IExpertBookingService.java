package com.hmdp.service;

import com.hmdp.dto.AppointmentFormDTO;
import java.util.*;

public interface IExpertBookingService {
  long request(long user, AppointmentFormDTO f);

  Map<String, Object> status(long user, long id);

  void publish(long user, long schedule);

  void drainOnce();

  void returnSlots();

  Map<String, Object> reconcile(long user, long schedule);

  void close(long user, long schedule);
}
