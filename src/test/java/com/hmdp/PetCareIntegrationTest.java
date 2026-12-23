package com.hmdp;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.hmdp.config.DemoDataInitializer;
import com.hmdp.dto.*;
import com.hmdp.entity.*;
import com.hmdp.service.*;
import com.hmdp.service.impl.VoucherOrderServiceImpl;
import com.hmdp.utils.*;
import java.nio.charset.StandardCharsets;
import java.time.*;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicInteger;
import javax.servlet.http.Cookie;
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
class PetCareIntegrationTest {
  @Autowired MockMvc mvc;
  @Autowired ObjectMapper json;
  @Autowired JdbcTemplate db;
  @Autowired StringRedisTemplate redis;
  @Autowired IPetService pets;
  @Autowired IAppointmentService appointments;
  @Autowired IMedicalRecordService medicalRecords;
  @Autowired IScheduleService schedules;
  @Autowired IShopService shops;
  @Autowired IBlogService notes;
  @Autowired IFollowService follows;
  @Autowired VoucherOrderServiceImpl worker;
  @Autowired ICouponOrderWriter writer;
  @Autowired DemoDataInitializer seed;

  @BeforeEach
  void reset() throws Exception {
    // 仅项目专用 Redis 16379 的 DB15；绝不连接默认6379或清空业务 DB0。
    assertEquals(
        16379,
        ((org.springframework.data.redis.connection.lettuce.LettuceConnectionFactory)
                redis.getConnectionFactory())
            .getPort());
    assertEquals(
        15,
        ((org.springframework.data.redis.connection.lettuce.LettuceConnectionFactory)
                redis.getConnectionFactory())
            .getDatabase());
    try (var c = redis.getConnectionFactory().getConnection()) {
      c.serverCommands().flushDb();
    }
    for (String table :
        List.of(
            "tb_medical_record",
            "tb_appointment",
            "tb_pet",
            "tb_note_like",
            "tb_follow",
            "tb_voucher_order")) db.update("DELETE FROM " + table);
    db.update("DELETE FROM tb_schedule");
    db.update("UPDATE tb_blog SET liked=0");
    db.update("DELETE FROM tb_blog WHERE id>2");
    db.update("UPDATE tb_seckill_voucher SET stock=20");
    seed.run(new org.springframework.boot.DefaultApplicationArguments());
    UserHolder.removeUser();
  }

  @AfterEach
  void clear() {
    UserHolder.removeUser();
  }

  void user(long id) {
    UserDTO u = new UserDTO();
    u.setId(id);
    u.setNickName("测试" + id);
    UserHolder.saveUser(u);
  }

  long pet(long owner) {
    PetFormDTO p = new PetFormDTO();
    p.setName("团子");
    p.setSpecies("猫");
    return pets.savePet(null, owner, p);
  }

  long slot() {
    return db.queryForObject("SELECT MIN(id) FROM tb_schedule WHERE doctor_id=1", Long.class);
  }

  AppointmentFormDTO booking(long pet, long slot) {
    var b = new AppointmentFormDTO();
    b.setPetId(pet);
    b.setScheduleId(slot);
    b.setReason("演示体检");
    return b;
  }

  String token(long id) {
    String token = "test-token-" + id;
    redis
        .opsForHash()
        .putAll(
            RedisConstants.LOGIN_USER_KEY + token,
            Map.of("id", String.valueOf(id), "nickName", "测试"));
    return token;
  }

  @Test
  void loginConsumesCodeLogoutAndAuthorization() throws Exception {
    String response =
        mvc.perform(post("/user/code").param("phone", "13800000001"))
            .andExpect(status().isOk())
            .andReturn()
            .getResponse()
            .getContentAsString();
    String code = json.readTree(response).path("data").path("demoCode").asText();
    assertEquals(6, code.length());
    String login =
        mvc.perform(
                post("/user/login")
                    .contentType("application/json")
                    .content("{\"phone\":\"13800000001\",\"code\":\"" + code + "\"}"))
            .andExpect(jsonPath("$.success").value(true))
            .andReturn()
            .getResponse()
            .getContentAsString();
    String t = json.readTree(login).path("data").asText();
    mvc.perform(get("/user/me").header("authorization", t))
        .andExpect(jsonPath("$.data.id").value("1"));
    mvc.perform(
            post("/user/login")
                .contentType("application/json")
                .content("{\"phone\":\"13800000001\",\"code\":\"" + code + "\"}"))
        .andExpect(jsonPath("$.success").value(false));
    mvc.perform(post("/user/logout").header("authorization", t)).andExpect(status().isOk());
    mvc.perform(get("/pets").header("authorization", t)).andExpect(status().isUnauthorized());
    mvc.perform(post("/hospitals").contentType("application/json").content("{}"))
        .andExpect(status().isUnauthorized());
    mvc.perform(
            post("/hospitals")
                .header("authorization", token(2))
                .contentType("application/json")
                .content("{}"))
        .andExpect(status().isForbidden());
  }

  @Test
  void concurrentAppointmentNeverOversellsAndCancelIsIdempotent() throws Exception {
    long slot = slot();
    db.update("UPDATE tb_schedule SET capacity=2,remaining=2 WHERE id=?", slot);
    List<Long> petIds = new ArrayList<>();
    for (int i = 0; i < 12; i++) petIds.add(pet(1));
    ExecutorService pool = Executors.newFixedThreadPool(8);
    AtomicInteger accepted = new AtomicInteger();
    List<Future<?>> tasks = new ArrayList<>();
    for (long pet : petIds)
      tasks.add(
          pool.submit(
              () -> {
                try {
                  appointments.book(1, booking(pet, slot));
                  accepted.incrementAndGet();
                } catch (IllegalArgumentException expected) {
                }
              }));
    for (var task : tasks) task.get(20, TimeUnit.SECONDS);
    pool.shutdownNow();
    assertEquals(2, accepted.get());
    assertEquals(
        0, db.queryForObject("SELECT remaining FROM tb_schedule WHERE id=?", Integer.class, slot));
    long id = ((Number) appointments.appointments(1).get(0).get("id")).longValue();
    appointments.cancel(1, id);
    appointments.cancel(1, id);
    assertEquals(
        1, db.queryForObject("SELECT remaining FROM tb_schedule WHERE id=?", Integer.class, slot));
  }

  @Test
  void ownerIsolationAndDuplicateBooking() {
    long pet = pet(1), slot = slot();
    assertThrows(IllegalArgumentException.class, () -> appointments.book(2, booking(pet, slot)));
    long id = appointments.book(1, booking(pet, slot));
    assertThrows(IllegalArgumentException.class, () -> appointments.book(1, booking(pet, slot)));
    assertThrows(IllegalArgumentException.class, () -> appointments.cancel(2, id));
    assertTrue(appointments.appointments(2).isEmpty());
    assertTrue(medicalRecords.records(2).isEmpty());
  }

  @Test
  void doctorWorkflowAndCompletedVisitCannotBeCancelled() {
    long id = appointments.book(1, booking(pet(1), slot()));
    var r = new MedicalRecordFormDTO();
    r.setDiagnosis("测试诊疗记录");
    r.setAdvice("测试医嘱");
    assertThrows(
        org.springframework.web.server.ResponseStatusException.class,
        () -> medicalRecords.complete(2, id, r));
    medicalRecords.complete(3, id, r);
    medicalRecords.complete(3, id, r);
    assertEquals(1, medicalRecords.records(1).size());
    assertEquals("COMPLETED", appointments.appointments(1).get(0).get("status"));
    assertThrows(IllegalArgumentException.class, () -> appointments.cancel(1, id));
  }

  @Test
  void scheduleAdminAndOverlapChecks() {
    var in = new ScheduleFormDTO();
    in.setDoctorId(1L);
    in.setCapacity(5);
    in.setStartTime(LocalDate.now().plusDays(2).atTime(9, 15));
    in.setEndTime(in.getStartTime().plusMinutes(30));
    assertThrows(
        org.springframework.web.server.ResponseStatusException.class,
        () -> schedules.addSchedule(2, in));
    assertThrows(IllegalArgumentException.class, () -> schedules.addSchedule(1, in));
    in.setStartTime(LocalDate.now().plusDays(10).atTime(9, 0));
    in.setEndTime(in.getStartTime().plusMinutes(45));
    schedules.addSchedule(1, in);
  }

  @Test
  void cacheGeoAndHyperLogLog() throws Exception {
    assertFalse(shops.queryById(999999L).getSuccess());
    assertEquals("", redis.opsForValue().get(RedisConstants.CACHE_SHOP_KEY + 999999));
    assertTrue(shops.queryById(1L).getSuccess());
    assertNotNull(redis.opsForValue().get(RedisConstants.CACHE_SHOP_KEY + 1));
    assertFalse(
        ((List<?>) shops.queryShopByType(1, 1, 120.14, 30.27).getData()).isEmpty(),
        () ->
            db.queryForList("SELECT id,place_kind,enabled,type_id FROM tb_shop WHERE id=1")
                .toString());
    Cookie cookie = new Cookie("petcare_visitor", "11111111-1111-1111-1111-111111111111");
    for (int i = 0; i < 3; i++)
      mvc.perform(get("/hospitals/1").cookie(cookie)).andExpect(status().isOk());
    assertEquals(1L, redis.opsForHyperLogLog().size("petcare:uv:" + LocalDate.now()));
  }

  @Test
  void likesFollowCommonFeedAndBitmap() throws Exception {
    user(1);
    follows.follow(2L, true);
    follows.follow(2L, true);
    assertEquals(1, db.queryForObject("SELECT COUNT(*) FROM tb_follow", Integer.class));
    user(3);
    follows.follow(2L, true);
    user(1);
    assertEquals(1, ((List<?>) follows.followCommons(3L).getData()).size());
    user(2);
    Blog b = new Blog();
    b.setShopId(1L);
    b.setTitle("就诊记录");
    b.setContent("测试发布与粉丝收件箱");
    notes.saveBlog(b);
    user(1);
    notes.likeBlog(b.getId());
    assertEquals(1L, redis.opsForZSet().size("petcare:blog:liked:" + b.getId()));
    assertEquals(1L, redis.opsForList().size("petcare:blog:recent:" + b.getId()));
    notes.likeBlog(b.getId());
    assertEquals(
        0, db.queryForObject("SELECT liked FROM tb_blog WHERE id=?", Integer.class, b.getId()));
    var feed =
        (ScrollResult) notes.queryBlogOfFollow(System.currentTimeMillis() + 1000, 0).getData();
    assertFalse(feed.getList().isEmpty());
    mvc.perform(post("/user/sign").header("authorization", token(1))).andExpect(status().isOk());
    mvc.perform(post("/user/sign").header("authorization", token(1))).andExpect(status().isOk());
    mvc.perform(get("/user/sign/count").header("authorization", token(1)))
        .andExpect(jsonPath("$.data").value(1));
  }

  @Test
  void couponLuaConcurrentIdempotentPendingRecoveryAndAck() throws Exception {
    db.update("UPDATE tb_seckill_voucher SET stock=3 WHERE voucher_id=1");
    redis.opsForValue().set("petcare:seckill:stock:1", "3");
    worker.ensureGroup();
    ExecutorService pool = Executors.newFixedThreadPool(8);
    List<Future<Result>> futures = new ArrayList<>();
    for (int i = 0; i < 24; i++) {
      long user = 100 + i % 8;
      futures.add(
          pool.submit(
              () -> {
                user(user);
                try {
                  return worker.seckillVoucher(1L);
                } finally {
                  UserHolder.removeUser();
                }
              }));
    }
    int accepted = 0;
    for (var future : futures) if (future.get(20, TimeUnit.SECONDS).getSuccess()) accepted++;
    pool.shutdownNow();
    assertEquals(3, accepted);
    var message =
        redis
            .opsForStream()
            .read(
                Consumer.from(VoucherOrderServiceImpl.GROUP, "crashed"),
                StreamReadOptions.empty().count(1),
                StreamOffset.create(VoucherOrderServiceImpl.STREAM, ReadOffset.lastConsumed()))
            .get(0);
    redis.execute(
        (RedisCallback<Object>)
            c ->
                c.execute(
                    "XCLAIM",
                    bytes(VoucherOrderServiceImpl.STREAM),
                    bytes(VoucherOrderServiceImpl.GROUP),
                    bytes("crashed"),
                    bytes("0"),
                    bytes(message.getId().getValue()),
                    bytes("IDLE"),
                    bytes("31000")));
    worker.drainOnce();
    worker.drainOnce();
    assertEquals(
        3,
        db.queryForObject(
            "SELECT COUNT(*) FROM tb_voucher_order WHERE voucher_id=1", Integer.class));
    assertEquals("0", redis.opsForValue().get("petcare:seckill:stock:1"));
    assertEquals(
        0L,
        redis
            .opsForStream()
            .pending(VoucherOrderServiceImpl.STREAM, VoucherOrderServiceImpl.GROUP)
            .getTotalPendingMessages());
  }

  @Test
  void couponInsertFailureRollsBackDatabaseStock() {
    VoucherOrder first = new VoucherOrder();
    first.setId(9001L);
    first.setUserId(1L);
    first.setVoucherId(1L);
    writer.persist(first);
    int before =
        db.queryForObject("SELECT stock FROM tb_seckill_voucher WHERE voucher_id=1", Integer.class);
    VoucherOrder duplicate = new VoucherOrder();
    duplicate.setId(9002L);
    duplicate.setUserId(1L);
    duplicate.setVoucherId(1L);
    assertThrows(
        org.springframework.dao.DuplicateKeyException.class, () -> writer.persist(duplicate));
    assertEquals(
        before,
        db.queryForObject(
            "SELECT stock FROM tb_seckill_voucher WHERE voucher_id=1", Integer.class));
    writer.persist(first);
    assertEquals(
        before,
        db.queryForObject(
            "SELECT stock FROM tb_seckill_voucher WHERE voucher_id=1", Integer.class));
  }

  @Test
  void restartNeverRefillsLostCouponStock() throws Exception {
    redis.delete("petcare:seckill:stock:1");
    seed.run(new org.springframework.boot.DefaultApplicationArguments());
    assertNull(redis.opsForValue().get("petcare:seckill:stock:1"));
    user(1);
    assertFalse(worker.seckillVoucher(1L).getSuccess());
  }

  private byte[] bytes(String s) {
    return s.getBytes(StandardCharsets.UTF_8);
  }
}
