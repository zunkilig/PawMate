package com.hmdp.service;

public interface IExpertBookingWriter {
  void persist(long request, long user, long pet, long schedule, String reason);
}
