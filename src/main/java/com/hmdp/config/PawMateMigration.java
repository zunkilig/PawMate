package com.hmdp.config;

import java.sql.*;
import javax.sql.DataSource;
import org.springframework.boot.*;
import org.springframework.core.annotation.Order;
import org.springframework.core.io.ClassPathResource;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.init.ResourceDatabasePopulator;
import org.springframework.stereotype.Component;

@Component
@Order(-100)
public class PawMateMigration implements ApplicationRunner {
  private final DataSource source;
  private final JdbcTemplate db;

  public PawMateMigration(DataSource s, JdbcTemplate d) {
    source = s;
    db = d;
  }

  public void run(ApplicationArguments args) throws Exception {
    db.execute("CREATE TABLE IF NOT EXISTS tb_schema_version(version INT PRIMARY KEY)");
    if (db.queryForObject("SELECT COUNT(*) FROM tb_schema_version WHERE version=2", Integer.class)
        == 0) {
      add("tb_pet", "avatar", "VARCHAR(512) DEFAULT ''");
      add("tb_pet", "personality", "VARCHAR(120) DEFAULT ''");
      add("tb_shop", "place_kind", "VARCHAR(20) DEFAULT 'HOSPITAL' NOT NULL");
      add("tb_shop", "enabled", "INT DEFAULT 1 NOT NULL");
      add("tb_schedule", "booking_type", "VARCHAR(20) DEFAULT 'NORMAL' NOT NULL");
      add("tb_schedule", "release_time", "TIMESTAMP NULL");
      add("tb_schedule", "closed_flag", "INT DEFAULT 0 NOT NULL");
      add("tb_schedule", "published_flag", "INT DEFAULT 0 NOT NULL");
      boolean mysql;
      try (Connection c = source.getConnection()) {
        mysql = c.getMetaData().getDatabaseProductName().contains("MySQL");
      }
      db.execute(
          mysql
              ? "ALTER TABLE tb_blog MODIFY shop_id BIGINT NULL"
              : "ALTER TABLE tb_blog ALTER COLUMN shop_id DROP NOT NULL");
      new ResourceDatabasePopulator(new ClassPathResource("db/pawmate-v2.sql")).execute(source);
      db.update("INSERT INTO tb_schema_version(version) VALUES(2)");
    }
    if (db.queryForObject("SELECT COUNT(*) FROM tb_schema_version WHERE version=3", Integer.class)
        == 0) {
      add("tb_review", "reply", "VARCHAR(1000) NULL");
      db.update("INSERT INTO tb_schema_version(version) VALUES(3)");
    }
  }

  private void add(String table, String column, String type) throws Exception {
    boolean exists = false;
    try (Connection c = source.getConnection();
        ResultSet r = c.getMetaData().getColumns(c.getCatalog(), null, table, null)) {
      while (r.next()) if (column.equalsIgnoreCase(r.getString("COLUMN_NAME"))) exists = true;
    }
    if (!exists) db.execute("ALTER TABLE " + table + " ADD COLUMN " + column + " " + type);
  }
}
