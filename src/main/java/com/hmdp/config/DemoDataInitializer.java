package com.hmdp.config;

import java.time.*;
import java.util.*;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.*;
import org.springframework.data.geo.Point;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionTemplate;

@org.springframework.core.annotation.Order(0)
@Component
public class DemoDataInitializer implements ApplicationRunner {
  private final JdbcTemplate db;
  private final StringRedisTemplate redis;
  private final TransactionTemplate tx;

  @Value("${petcare.seed:false}")
  private boolean seed;

  public DemoDataInitializer(JdbcTemplate d, StringRedisTemplate r, TransactionTemplate t) {
    db = d;
    redis = r;
    tx = t;
  }

  public void run(ApplicationArguments args) {
    boolean fresh = seed && db.queryForObject("SELECT COUNT(*) FROM tb_shop", Integer.class) == 0;
    if (seed) tx.executeWithoutResult(s -> seed());
    // GEO 索引来自数据库，启动时补齐；不清空其他项目的 Redis 数据。
    db.queryForList("SELECT id,type_id,x,y FROM tb_shop WHERE place_kind='HOSPITAL' AND enabled=1")
        .forEach(
            h -> {
              if (h.get("x") != null && h.get("y") != null)
                redis
                    .opsForGeo()
                    .add(
                        "petcare:shop:geo:" + h.get("type_id"),
                        new Point(
                            ((Number) h.get("x")).doubleValue(),
                            ((Number) h.get("y")).doubleValue()),
                        h.get("id").toString());
            });
    db.queryForList("SELECT voucher_id,stock FROM tb_seckill_voucher")
        .forEach(
            v -> {
              String id = v.get("voucher_id").toString();
              // Redis 丢失后若已有订单，不自动重建库存，避免忽略尚未落库的消息。
              if (fresh
                  && db.queryForObject(
                          "SELECT COUNT(*) FROM tb_voucher_order WHERE voucher_id=?",
                          Integer.class,
                          v.get("voucher_id"))
                      == 0)
                redis
                    .opsForValue()
                    .setIfAbsent("petcare:seckill:stock:" + id, v.get("stock").toString());
            });
  }

  private void seed() {
    if (db.queryForObject("SELECT COUNT(*) FROM tb_shop", Integer.class) == 0) {
      db.update(
          "INSERT INTO tb_shop_type(id,name,icon,sort)"
              + " VALUES(1,'综合医院','',1),(2,'猫科专诊','',2),(3,'体检与疫苗','',3)");
      String[] names = {"宠安动物医院 · 西湖院", "猫宁猫科诊所", "安心宠物体检中心"};
      double[] xs = {120.1302, 120.1510, 120.1740}, ys = {30.2700, 30.2780, 30.2590};
      for (int i = 0; i < 3; i++)
        db.update(
            "INSERT INTO"
                + " tb_shop(id,name,type_id,images,area,address,x,y,avg_price,score,open_hours)"
                + " VALUES(?,?,?,'','杭州','杭州示例院区（演示数据）',?,?,?,?,'09:00-18:00')",
            i + 1,
            names[i],
            i + 1,
            xs[i],
            ys[i],
            120 + i * 30,
            48);
      db.update(
          "INSERT INTO tb_user(id,phone,nick_name,icon)"
              + " VALUES(1,'13800000001','团子的铲屎官',''),(2,'13800000002','猫宁护理师','')");
      db.update(
          "INSERT INTO tb_doctor(id,hospital_id,name,specialty,title,introduction)"
              + " VALUES(1,1,'林医生','犬猫内科、健康检查','主治兽医','演示医生资料'),(2,1,'周医生','皮肤科、疫苗咨询','执业兽医','演示医生资料'),(3,2,'陈医生','猫科专诊','主治兽医','演示医生资料'),(4,3,'许医生','健康体检','执业兽医','演示医生资料')");
      db.update(
          "INSERT INTO tb_blog(id,shop_id,user_id,title,content,images)"
              + " VALUES(1,1,1,'带团子完成了年度体检','记录预约、到院和体检的过程，提前带好既往病历会更方便。',''),(2,2,2,'第一次带猫咪出门的准备清单','提前适应航空箱，带上熟悉的小毯子，向医院说明宠物状态。','')");
      db.update(
          "INSERT INTO"
              + " tb_voucher(id,shop_id,title,sub_title,rules,pay_value,actual_value,type,status)"
              + " VALUES(1,1,'新客基础体检体验券','每日限量 ·"
              + " 每人限领一次','演示优惠券，无真实支付或医疗服务；到院服务以医院确认为准',9900,19900,1,1),(2,2,'猫咪健康检查体验券','限量领取','演示优惠券，无真实支付',12900,25900,1,1)");
      for (long id = 1; id <= 2; id++)
        db.update(
            "INSERT INTO tb_seckill_voucher(voucher_id,stock,begin_time,end_time) VALUES(?,20,?,?)",
            id,
            LocalDateTime.now().minusDays(1),
            LocalDateTime.now().plusDays(30));
    }
    if (db.queryForObject("SELECT COUNT(*) FROM tb_staff_role", Integer.class) == 0) {
      db.update("INSERT INTO tb_user(id,phone,nick_name,icon) VALUES(3,'13800000003','林医生','')");
      db.update(
          "INSERT INTO tb_staff_role(user_id,role,doctor_id,hospital_id)"
              + " VALUES(1,'ADMIN',NULL,1),(3,'DOCTOR',1,1)");
    }
    for (var doctor : db.queryForList("SELECT id FROM tb_doctor"))
      for (int day = 1; day <= 7; day++)
        for (int hour : new int[] {9, 10, 14, 15}) {
          LocalDateTime start = LocalDate.now().plusDays(day).atTime(hour, 0);
          if (db.queryForObject(
                  "SELECT COUNT(*) FROM tb_schedule WHERE doctor_id=? AND start_time=?",
                  Integer.class,
                  doctor.get("id"),
                  start)
              == 0)
            db.update(
                "INSERT INTO tb_schedule(doctor_id,start_time,end_time,capacity,remaining)"
                    + " VALUES(?,?,?,3,3)",
                doctor.get("id"),
                start,
                start.plusMinutes(45));
        }
  }
}
