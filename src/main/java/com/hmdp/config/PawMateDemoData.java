package com.hmdp.config;

import com.hmdp.service.IPlaceService;
import java.time.*;
import javax.annotation.Resource;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.*;
import org.springframework.core.annotation.Order;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

@Component
@Order(100)
public class PawMateDemoData implements ApplicationRunner {
  @Resource private JdbcTemplate db;
  @Resource private IPlaceService places;

  @Value("${petcare.seed:false}")
  private boolean seed;

  public void run(ApplicationArguments args) {
    if (seed
        && db.queryForObject("SELECT COUNT(*) FROM tb_shop WHERE id=1001", Integer.class) == 0) {
      String[] kinds = {"GROOMING", "PARK", "BOARDING", "CAFE"},
          names = {"毛球洗护小屋", "爪印友好草坪", "尾巴寄养公寓", "毛孩子咖啡馆"};
      for (int i = 0; i < 4; i++) {
        db.update(
            "INSERT INTO tb_shop(id,name,type_id,place_kind,area,address,x,y,avg_price,open_hours)"
                + " VALUES(?,?,?,?,?,?,?,?,?,?)",
            1001 + i,
            names[i],
            1,
            kinds[i],
            "杭州",
            "杭州本地演示场所",
            120.14 + i * 0.004,
            30.27 + i * 0.002,
            30 + i * 10,
            "09:00–21:00");
      }
      db.update(
          "INSERT INTO tb_shop_tag(shop_id,tag)"
              + " VALUES(1,'猫狗分区'),(1,'免费停车'),(2,'猫专科'),(1001,'独立包间'),(1002,'允许大型犬'),(1002,'户外活动'),(1003,'独立房间'),(1004,'户外座位'),(1004,'可携宠入内')");
    }
    for (var s : places.list()) places.index(null, s);
  }
}
