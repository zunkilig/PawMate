package com.hmdp;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.hmdp.config.*;
import com.hmdp.dto.*;
import com.hmdp.entity.*;
import com.hmdp.service.*;
import com.hmdp.service.impl.ExpertBookingServiceImpl;
import com.hmdp.utils.*;
import java.time.*;
import java.util.*;
import java.util.concurrent.*;
import org.junit.jupiter.api.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.data.redis.connection.stream.*;
import org.springframework.data.redis.core.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class PawMateIntegrationTest {
  @Autowired JdbcTemplate db;
  @Autowired StringRedisTemplate redis;
  @Autowired IPetService pets;
  @Autowired IAppointmentService appointments;
  @Autowired IMedicalRecordService records;
  @Autowired IReviewService reviews;
  @Autowired IPetCheckinService checkins;
  @Autowired IReminderService reminders;
  @Autowired INotificationService notices;
  @Autowired IExpertBookingService expert;
  @Autowired IPlaceService places;
  @Autowired INoteFavoriteService community;
  @Autowired IBlogService blogs;
  @Autowired DemoDataInitializer seed;
  @Autowired MockMvc mvc;
  @Autowired ObjectMapper json;
  @Autowired ShopCache profileCache;
  @Autowired IShopService hospitals;

  @BeforeEach
  void reset() throws Exception {
    var factory =
        (org.springframework.data.redis.connection.lettuce.LettuceConnectionFactory)
            redis.getConnectionFactory();
    assertEquals(16379, factory.getPort());
    assertEquals(15, factory.getDatabase());
    try (var c = factory.getConnection()) {
      c.serverCommands().flushDb();
    }
    for (String t :
        List.of(
            "tb_review",
            "tb_cache_event",
            "tb_slot_event",
            "tb_notification",
            "tb_reminder",
            "tb_pet_checkin",
            "tb_pet_measurement",
            "tb_doctor_watch",
            "tb_note_favorite",
            "tb_blog_comments",
            "tb_medical_record",
            "tb_appointment",
            "tb_pet",
            "tb_schedule")) db.update("DELETE FROM " + t);
    db.update(
        "DELETE FROM tb_shop_tag WHERE shop_id IN (SELECT id FROM tb_shop WHERE name LIKE '测试公园%'"
            + " OR name='新增友好场所')");
    db.update("DELETE FROM tb_shop WHERE name LIKE '测试公园%' OR name='新增友好场所'");
    seed.run(new org.springframework.boot.DefaultApplicationArguments());
    for (Shop s : places.list()) places.index(null, s);
    UserHolder.removeUser();
  }

  @AfterEach
  void clear() {
    UserHolder.removeUser();
  }

  long pet(long owner) {
    PetFormDTO f = new PetFormDTO();
    f.setName("奶盖");
    f.setSpecies("猫");
    return pets.savePet(null, owner, f);
  }

  long slot() {
    return db.queryForObject("SELECT MIN(id) FROM tb_schedule WHERE doctor_id=1", Long.class);
  }

  AppointmentFormDTO form(long pet, long slot) {
    AppointmentFormDTO f = new AppointmentFormDTO();
    f.setPetId(pet);
    f.setScheduleId(slot);
    f.setReason("演示体检");
    return f;
  }

  String token(long user) {
    String t = "paw-test-" + user;
    redis
        .opsForHash()
        .putAll(
            RedisConstants.LOGIN_USER_KEY + t,
            Map.of("id", String.valueOf(user), "nickName", "演示"));
    return t;
  }

  void user(long id) {
    UserDTO u = new UserDTO();
    u.setId(id);
    UserHolder.saveUser(u);
  }

  long expertSlot(int capacity) {
    long id = slot();
    db.update(
        "UPDATE tb_schedule SET booking_type='EXPERT',capacity=?,remaining=?,release_time=? WHERE"
            + " id=?",
        capacity,
        capacity,
        LocalDateTime.now().minusMinutes(1),
        id);
    return id;
  }

  @Test
  void verifiedReviewIsPrivateAndOnePerCompletedAppointment() throws Exception {
    long p = pet(1), id = appointments.book(1, form(p, slot()));
    ReviewFormDTO f = new ReviewFormDTO();
    f.setCommunication(5);
    f.setWaiting(4);
    f.setFriendliness(5);
    f.setContent("服务沟通很耐心");
    assertThrows(IllegalArgumentException.class, () -> reviews.create(1, id, f));
    MedicalRecordFormDTO record = new MedicalRecordFormDTO();
    record.setDiagnosis("PRIVATE_DIAGNOSIS");
    records.complete(3, id, record);
    assertThrows(IllegalArgumentException.class, () -> reviews.create(2, id, f));
    reviews.create(1, id, f);
    assertThrows(IllegalArgumentException.class, () -> reviews.create(1, id, f));
    String publicView = json.writeValueAsString(reviews.publicList(null));
    assertFalse(publicView.contains("PRIVATE_DIAGNOSIS"));
    assertFalse(publicView.contains("138000"));
    assertFalse(publicView.contains("appointment_id"));
    mvc.perform(get("/reviews").header("authorization", token(1)))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.data[0].communication").value(5));
  }

  @Test
  void twoPetsAndKindsHaveIndependentDurableBitmaps() {
    long a = pet(1), b = pet(1);
    checkins.mark(1, a, "FEED");
    checkins.mark(1, a, "FEED");
    checkins.mark(1, b, "WALK");
    String m = YearMonth.now().toString();
    assertEquals(1L, checkins.calendar(1, a, "FEED", m).get("total"));
    assertEquals(0L, checkins.calendar(1, b, "FEED", m).get("total"));
    assertThrows(IllegalArgumentException.class, () -> checkins.mark(2, a, "FEED"));
    redis.delete("paw:checkin:" + a + ":FEED:" + m.replace("-", ""));
    assertEquals(1L, checkins.calendar(1, a, "FEED", m).get("total"));
    assertThrows(IllegalArgumentException.class, () -> checkins.calendar(1, a, "FEED", "bad"));
  }

  @Test
  void reminderRescheduleAndRetriesOnlyProduceOneNotification() {
    long pet = pet(1);
    ReminderFormDTO f = new ReminderFormDTO();
    f.setPetId(pet);
    f.setTitle("驱虫日历");
    f.setDueTime(LocalDateTime.now().plusDays(1));
    long id = reminders.schedule(1, null, f);
    assertThrows(IllegalArgumentException.class, () -> reminders.schedule(2, id, f));
    db.update(
        "UPDATE tb_reminder SET due_time=? WHERE id=?", LocalDateTime.now().minusMinutes(1), id);
    reminders.deliver(id);
    reminders.deliver(id);
    assertEquals(1, notices.mine(1).size());
    assertEquals("SENT", reminders.getById(id).getStatus());
    assertThrows(
        IllegalArgumentException.class, () -> notices.read(2, notices.mine(1).get(0).getId()));
  }

  @Test
  void geoFiltersBeforePaginationAndNonHospitalsCannotBeBooked() throws Exception {
    // More than a page of nearer unsuitable locations cannot hide the matching far candidate.
    long farId = 0;
    for (int i = 0; i < 12; i++) {
      Shop s =
          new Shop()
              .setId(2000L + i)
              .setName("测试公园" + i)
              .setTypeId(1L)
              .setPlaceKind("PARK")
              .setEnabled(1)
              .setX(120.14 + i * 0.0001)
              .setY(30.27);
      places.save(s);
      places.index(null, s);
      farId = s.getId();
    }
    db.update("INSERT INTO tb_shop_tag(shop_id,tag) VALUES(?,'测试大型犬')", farId);
    var found = places.nearby("PARK", 120.14, 30.27, 5000, "测试大型犬", 1);
    assertEquals(String.valueOf(farId), found.get(0).get("id"));
    mvc.perform(get("/hospitals/" + farId).header("authorization", token(1)))
        .andExpect(jsonPath("$.success").value(false));
    assertThrows(
        IllegalArgumentException.class,
        () -> places.nearby("PARK", Double.NaN, 30.27, 5000, null, 1));
  }

  @Test
  void expertTimeWindowNormalEntryAndLostStockAreGuarded() {
    long s = expertSlot(2), p = pet(1);
    db.update(
        "UPDATE tb_schedule SET release_time=? WHERE id=?", LocalDateTime.now().plusHours(1), s);
    expert.publish(1, s);
    assertThrows(IllegalArgumentException.class, () -> expert.request(1, form(p, s)));
    assertThrows(IllegalArgumentException.class, () -> appointments.book(1, form(p, s)));
    redis.delete("paw:expert:stock:" + s);
    assertThrows(IllegalArgumentException.class, () -> expert.publish(1, s));
    redis.delete("paw:expert:batch:" + s);
    assertThrows(IllegalArgumentException.class, () -> expert.publish(1, s));
  }

  @Test
  void expertConcurrentRequestsCannotOversell() throws Exception {
    long s = expertSlot(2);
    expert.publish(1, s);
    ExecutorService pool = Executors.newFixedThreadPool(8);
    CountDownLatch start = new CountDownLatch(1);
    List<Future<Boolean>> futures = new ArrayList<>();
    for (int i = 0; i < 12; i++) {
      long p = pet(1);
      futures.add(
          pool.submit(
              () -> {
                start.await();
                try {
                  expert.request(1, form(p, s));
                  return true;
                } catch (IllegalArgumentException e) {
                  return false;
                }
              }));
    }
    start.countDown();
    int accepted = 0;
    try {
      for (var f : futures) if (f.get(15, TimeUnit.SECONDS)) accepted++;
    } finally {
      pool.shutdownNow();
    }
    assertEquals(2, accepted);
    expert.drainOnce();
    expert.drainOnce();
    assertEquals(
        2,
        db.queryForObject(
            "SELECT COUNT(*) FROM tb_appointment WHERE schedule_id=?", Integer.class, s));
    assertEquals(
        0, db.queryForObject("SELECT remaining FROM tb_schedule WHERE id=?", Integer.class, s));
    assertEquals(
        0L,
        redis
            .opsForStream()
            .pending(ExpertBookingServiceImpl.STREAM, ExpertBookingServiceImpl.GROUP)
            .getTotalPendingMessages());
  }

  @Test
  void expertCancellationAndOldReplayDoNotReleaseNewOccupant() {
    long s = expertSlot(2), p = pet(1);
    expert.publish(1, s);
    long first = expert.request(1, form(p, s));
    assertThrows(IllegalArgumentException.class, () -> expert.request(1, form(p, s)));
    expert.drainOnce();
    appointments.cancel(1, first);
    appointments.cancel(1, first);
    expert.returnSlots();
    assertEquals("2", redis.opsForValue().get("paw:expert:stock:" + s));
    long second = expert.request(1, form(p, s));
    expert.returnSlots();
    expert.drainOnce();
    assertEquals("1", redis.opsForValue().get("paw:expert:stock:" + s));
    assertEquals(
        String.valueOf(second), redis.opsForHash().get("paw:expert:holds:" + s, String.valueOf(p)));
    assertEquals("CONFIRMED", expert.status(1, second).get("status"));
  }

  @Test
  void expertFailureCompensatesOnceAndDoesNotCreateAppointment() {
    long s = expertSlot(1), p = pet(1);
    expert.publish(1, s);
    long id = expert.request(1, form(p, s));
    db.update("UPDATE tb_schedule SET closed_flag=1 WHERE id=?", s);
    expert.drainOnce();
    expert.drainOnce();
    assertEquals("FAILED", expert.status(1, id).get("status"));
    assertEquals("1", redis.opsForValue().get("paw:expert:stock:" + s));
    assertEquals(
        0, db.queryForObject("SELECT COUNT(*) FROM tb_appointment WHERE id=?", Integer.class, id));
  }

  @Test
  void expertPendingFromStoppedConsumerIsClaimed() {
    long s = expertSlot(1);
    expert.publish(1, s);
    expert.drainOnce();
    long id = expert.request(1, form(pet(1), s));
    var msg =
        redis
            .opsForStream()
            .read(
                Consumer.from(ExpertBookingServiceImpl.GROUP, "stopped"),
                StreamReadOptions.empty().count(1),
                StreamOffset.create(ExpertBookingServiceImpl.STREAM, ReadOffset.lastConsumed()))
            .get(0);
    redis.execute(
        (RedisCallback<Object>)
            c ->
                c.execute(
                    "XCLAIM",
                    b(ExpertBookingServiceImpl.STREAM),
                    b(ExpertBookingServiceImpl.GROUP),
                    b("stopped"),
                    b("0"),
                    b(msg.getId().getValue()),
                    b("IDLE"),
                    b("31000")));
    expert.drainOnce();
    assertEquals("CONFIRMED", expert.status(1, id).get("status"));
  }

  @Test
  void shutdownCancelsOnlyBookedAndNotifiesOwner() {
    long s = slot(), id = appointments.book(1, form(pet(1), s));
    expert.close(1, s);
    assertEquals(
        "CANCELLED",
        db.queryForObject("SELECT status FROM tb_appointment WHERE id=?", String.class, id));
    assertFalse(notices.mine(1).isEmpty());
    assertThrows(IllegalArgumentException.class, () -> appointments.book(1, form(pet(1), s)));
    assertThrows(
        org.springframework.web.server.ResponseStatusException.class, () -> expert.close(2, s));
  }

  @Test
  void communityAllowsDailyNotesAndFavoriteIsIdempotent() {
    user(1);
    Blog b = new Blog().setTitle("今天散步了").setContent("和小伙伴一起晒太阳");
    blogs.saveBlog(b);
    community.favorite(1, b.getId(), true);
    community.favorite(1, b.getId(), true);
    assertEquals(1, community.mine(1).size());
    community.comment(2, b.getId(), "好可爱");
    assertEquals(1, community.comments(b.getId()).size());
    assertEquals(1, notices.mine(1).size());
    community.favorite(1, b.getId(), false);
    assertTrue(community.mine(1).isEmpty());
  }

  @Test
  void migrationIsRepeatableAndPreservesCoreData() throws Exception {
    new PawMateMigration(db.getDataSource(), db)
        .run(new org.springframework.boot.DefaultApplicationArguments());
    assertEquals(
        1,
        db.queryForObject("SELECT COUNT(*) FROM tb_schema_version WHERE version=2", Integer.class));
    assertTrue(db.queryForObject("SELECT COUNT(*) FROM tb_user", Integer.class) >= 3);
  }

  @Test
  void cacheExperimentsKeepNewPlacesVisibleAndSurviveFilterLoss() {
    org.springframework.test.util.ReflectionTestUtils.setField(profileCache, "local", true);
    org.springframework.test.util.ReflectionTestUtils.setField(profileCache, "bloom", true);
    try {
      profileCache.warm();
      Shop first = profileCache.get(1);
      assertNotNull(first);
      Shop change = new Shop().setId(1L).setName(first.getName() + " · 更新");
      hospitals.update(change);
      assertTrue(profileCache.get(1).getName().endsWith("更新"));
      Shop added =
          new Shop()
              .setName("新增友好场所")
              .setTypeId(1L)
              .setPlaceKind("CAFE")
              .setEnabled(1)
              .setX(120.14)
              .setY(30.27);
      PlaceFormDTO f = new PlaceFormDTO();
      f.setPlace(added);
      long id = places.maintain(1, f);
      assertNotNull(profileCache.get(id));
      redis.delete("paw:bloom:shops:v1");
      profileCache.invalidate(1);
      redis.delete(RedisConstants.CACHE_SHOP_KEY + 1);
      assertNotNull(profileCache.get(1));
    } finally {
      org.springframework.test.util.ReflectionTestUtils.setField(profileCache, "local", false);
      org.springframework.test.util.ReflectionTestUtils.setField(profileCache, "bloom", false);
      profileCache.invalidate(1);
    }
  }

  @Test
  void concurrentReviewSubmissionsOnlyCreateOneRecord() throws Exception {
    long id = appointments.book(1, form(pet(1), slot()));
    MedicalRecordFormDTO record = new MedicalRecordFormDTO();
    record.setDiagnosis("演示");
    records.complete(3, id, record);
    ReviewFormDTO f = new ReviewFormDTO();
    f.setCommunication(5);
    f.setWaiting(5);
    f.setFriendliness(5);
    f.setContent("演示评价");
    ExecutorService pool = Executors.newFixedThreadPool(6);
    CountDownLatch start = new CountDownLatch(1);
    List<Future<Boolean>> jobs = new ArrayList<>();
    for (int i = 0; i < 6; i++)
      jobs.add(
          pool.submit(
              () -> {
                start.await();
                try {
                  reviews.create(1, id, f);
                  return true;
                } catch (IllegalArgumentException e) {
                  return false;
                }
              }));
    start.countDown();
    int success = 0;
    try {
      for (var j : jobs) if (j.get(10, TimeUnit.SECONDS)) success++;
    } finally {
      pool.shutdownNow();
    }
    assertEquals(1, success);
    Review r = reviews.list().get(0);
    reviews.reply(3, r.getId(), "感谢您的反馈");
    assertEquals("感谢您的反馈", reviews.getById(r.getId()).getReply());
    assertThrows(
        org.springframework.web.server.ResponseStatusException.class,
        () -> reviews.reply(2, r.getId(), "越权"));
  }

  @Test
  void cancellationAndCompletionCannotBothSucceed() throws Exception {
    long slot = slot(), id = appointments.book(1, form(pet(1), slot));
    MedicalRecordFormDTO f = new MedicalRecordFormDTO();
    f.setDiagnosis("演示接诊");
    ExecutorService pool = Executors.newFixedThreadPool(2);
    CountDownLatch start = new CountDownLatch(1);
    Future<Boolean> cancel =
        pool.submit(
            () -> {
              start.await();
              try {
                appointments.cancel(1, id);
                return true;
              } catch (IllegalArgumentException e) {
                return false;
              }
            });
    Future<Boolean> complete =
        pool.submit(
            () -> {
              start.await();
              try {
                records.complete(3, id, f);
                return true;
              } catch (IllegalArgumentException e) {
                return false;
              }
            });
    start.countDown();
    try {
      assertNotEquals(cancel.get(10, TimeUnit.SECONDS), complete.get(10, TimeUnit.SECONDS));
    } finally {
      pool.shutdownNow();
    }
    String status =
        db.queryForObject("SELECT status FROM tb_appointment WHERE id=?", String.class, id);
    assertEquals(
        "COMPLETED".equals(status) ? 2 : 3,
        db.queryForObject("SELECT remaining FROM tb_schedule WHERE id=?", Integer.class, slot));
    assertEquals(
        "COMPLETED".equals(status) ? 1 : 0,
        db.queryForObject(
            "SELECT COUNT(*) FROM tb_medical_record WHERE appointment_id=?", Integer.class, id));
  }

  private byte[] b(String s) {
    return s.getBytes(java.nio.charset.StandardCharsets.UTF_8);
  }
}
