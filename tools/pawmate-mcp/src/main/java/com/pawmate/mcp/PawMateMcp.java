package com.pawmate.mcp;

import com.fasterxml.jackson.databind.*;
import io.modelcontextprotocol.json.McpJsonDefaults;
import io.modelcontextprotocol.server.*;
import io.modelcontextprotocol.server.transport.StdioServerTransportProvider;
import io.modelcontextprotocol.spec.McpSchema;
import java.net.*;
import java.net.http.*;
import java.time.*;
import java.util.*;
import java.util.concurrent.CountDownLatch;

/** 单用户本机只读桥接。身份来自进程环境，工具参数不能指定任意用户、SQL或URL。 */
public final class PawMateMcp {
  private static final ObjectMapper JSON = new ObjectMapper();
  private static final HttpClient HTTP =
      HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(3)).build();
  private static final String BASE =
      System.getenv().getOrDefault("PAWMATE_BASE_URL", "http://127.0.0.1:18081");
  private static final String TOKEN = System.getenv().getOrDefault("PAWMATE_TOKEN", "");

  public static void main(String[] args) throws Exception {
    URI base = URI.create(BASE);
    if (!Set.of("127.0.0.1", "localhost", "::1").contains(base.getHost())
        || !"http".equals(base.getScheme())
        || base.getUserInfo() != null) throw new IllegalArgumentException("只允许本机 HTTP 后端");
    var server =
        McpServer.sync(new StdioServerTransportProvider(McpJsonDefaults.getMapper()))
            .serverInfo("pawmate-query-tools", "1.0.0")
            .capabilities(McpSchema.ServerCapabilities.builder().tools(false).build())
            .build();
    tool(
        server,
        "find_nearby_hospitals",
        "查询指定坐标附近5公里的医院，返回距离。默认类型1为综合医院。",
        Map.of(
            "x",
            number(),
            "y",
            number(),
            "typeId",
            idSchema(),
            "page",
            Map.of("type", "integer", "minimum", 1, "maximum", 100)),
        List.of("x", "y"));
    tool(
        server,
        "list_hospital_doctors",
        "根据医院ID查询医生、专长及职称。",
        Map.of("hospitalId", idSchema()),
        List.of("hospitalId"));
    tool(
        server,
        "list_available_slots",
        "查询未来8天可预约时段，过滤满号、停诊和未开放的专家号，余号仅为查询时快照。可指定日期yyyy-MM-dd。",
        Map.of(
            "doctorId",
            idSchema(),
            "date",
            Map.of("type", "string", "pattern", "^[0-9]{4}-[0-9]{2}-[0-9]{2}$")),
        List.of("doctorId"));
    Runtime.getRuntime().addShutdownHook(new Thread(server::close));
    new CountDownLatch(1).await();
  }

  private static Map<String, Object> number() {
    return Map.of("type", "number");
  }

  private static Map<String, Object> idSchema() {
    return Map.of("type", "string", "pattern", "^[1-9][0-9]{0,18}$");
  }

  private static void tool(
      McpSyncServer server,
      String name,
      String description,
      Map<String, Object> properties,
      List<String> required) {
    var schema =
        Map.<String, Object>of(
            "type",
            "object",
            "properties",
            properties,
            "required",
            required,
            "additionalProperties",
            false);
    server.addTool(
        McpServerFeatures.SyncToolSpecification.builder()
            .tool(McpSchema.Tool.builder(name, schema).description(description).build())
            .callHandler(
                (exchange, request) -> {
                  try {
                    var input =
                        request.arguments() == null
                            ? Map.<String, Object>of()
                            : request.arguments();
                    if (!properties.keySet().containsAll(input.keySet())
                        || !input.keySet().containsAll(required))
                      throw new IllegalArgumentException("参数缺失或含不支持的字段");
                    return McpSchema.CallToolResult.builder()
                        .addTextContent(JSON.writeValueAsString(call(name, input)))
                        .isError(false)
                        .build();
                  } catch (IllegalArgumentException e) {
                    return error(e.getMessage());
                  } catch (java.net.http.HttpTimeoutException e) {
                    return error("后端查询超时，请稍后重试");
                  } catch (Exception e) {
                    System.err.println(
                        "Tool call failed: " + e.getClass().getSimpleName() + " " + e.getMessage());
                    return error("后端暂不可用，请确认服务已启动");
                  }
                })
            .build());
  }

  private static McpSchema.CallToolResult error(String message) {
    return McpSchema.CallToolResult.builder().addTextContent(message).isError(true).build();
  }

  private static String id(Object value) {
    String s = String.valueOf(value);
    if (!s.matches("[1-9][0-9]{0,18}")) throw new IllegalArgumentException("ID应为正整数字符串");
    try {
      Long.parseLong(s);
    } catch (Exception e) {
      throw new IllegalArgumentException("ID超出范围");
    }
    return s;
  }

  private static Object call(String name, Map<String, Object> in) throws Exception {
    if (name.equals("find_nearby_hospitals")) {
      double x = Double.parseDouble(in.get("x").toString()),
          y = Double.parseDouble(in.get("y").toString());
      if (!Double.isFinite(x) || !Double.isFinite(y) || x < -180 || x > 180 || y < -85 || y > 85)
        throw new IllegalArgumentException("坐标超出范围");
      String page = id(in.getOrDefault("page", "1"));
      if (Long.parseLong(page) > 100) throw new IllegalArgumentException("页码超出范围");
      JsonNode rows =
          get(
              "/hospitals/of/type?x="
                  + x
                  + "&y="
                  + y
                  + "&typeId="
                  + id(in.getOrDefault("typeId", "1"))
                  + "&current="
                  + page);
      List<Map<String, Object>> out = new ArrayList<>();
      for (JsonNode r : rows) {
        out.add(select(r, List.of("id", "name", "address", "distance")));
      }
      return Map.of("hospitals", out);
    }
    if (name.equals("list_hospital_doctors")) {
      String hospital = id(in.get("hospitalId"));
      get("/hospitals/" + hospital);
      JsonNode rows = get("/hospitals/" + hospital + "/doctors");
      List<Map<String, Object>> out = new ArrayList<>();
      for (JsonNode r : rows) out.add(select(r, List.of("id", "name", "specialty", "title")));
      return Map.of("doctors", out);
    }
    LocalDate day = null, today = LocalDate.now(ZoneId.of("Asia/Shanghai"));
    if (in.get("date") != null) {
      try {
        day = LocalDate.parse(in.get("date").toString());
      } catch (Exception e) {
        throw new IllegalArgumentException("日期格式应为yyyy-MM-dd");
      }
      if (day.isBefore(today) || day.isAfter(today.plusDays(8)))
        throw new IllegalArgumentException("只支持今天起未来8天");
    }
    JsonNode rows = get("/doctors/" + id(in.get("doctorId")) + "/schedules");
    List<Map<String, Object>> out = new ArrayList<>();
    boolean had = false;
    LocalDateTime now = LocalDateTime.now(ZoneId.of("Asia/Shanghai"));
    for (JsonNode r : rows) {
      LocalDateTime time = time(r.path("start_time"));
      if (day != null && !time.toLocalDate().equals(day)) continue;
      had = true;
      if (r.path("remaining").asInt() <= 0 || r.path("closed_flag").asInt() != 0) continue;
      if ("EXPERT".equals(r.path("booking_type").asText())
          && r.hasNonNull("release_time")
          && time(r.get("release_time")).isAfter(now)) continue;
      Map<String, Object> slot = select(r, List.of("id", "remaining", "booking_type"));
      slot.put("startTime", time.toString());
      slot.put("endTime", time(r.get("end_time")).toString());
      out.add(slot);
    }
    return Map.of(
        "slots", out, "message", out.isEmpty() ? (had ? "该日期没有可预约号源" : "该日期暂无排班") : "余号以实际提交结果为准");
  }

  private static Map<String, Object> select(JsonNode row, List<String> fields) {
    Map<String, Object> out = new LinkedHashMap<>();
    for (String f : fields)
      if (row.hasNonNull(f))
        out.put(
            f, f.equals("id") ? row.get(f).asText() : JSON.convertValue(row.get(f), Object.class));
    return out;
  }

  private static LocalDateTime time(JsonNode value) {
    if (value.isNumber())
      return LocalDateTime.ofInstant(
          Instant.ofEpochMilli(value.asLong()), ZoneId.of("Asia/Shanghai"));
    String text = value.asText().replace(" ", "T");
    try {
      return LocalDateTime.parse(text);
    } catch (java.time.format.DateTimeParseException e) {
      return OffsetDateTime.parse(text)
          .atZoneSameInstant(ZoneId.of("Asia/Shanghai"))
          .toLocalDateTime();
    }
  }

  private static JsonNode get(String path) throws Exception {
    if (TOKEN.isBlank()) throw new IllegalArgumentException("请设置 PAWMATE_TOKEN 后重新启动工具服务");
    HttpResponse<String> response =
        HTTP.send(
            HttpRequest.newBuilder(URI.create(BASE + path))
                .timeout(Duration.ofSeconds(5))
                .header("authorization", TOKEN)
                .GET()
                .build(),
            HttpResponse.BodyHandlers.ofString());
    if (response.statusCode() == 401)
      throw new IllegalArgumentException("登录已过期，请更新 PAWMATE_TOKEN 并重启工具服务");
    JsonNode data = JSON.readTree(response.body());
    if (response.statusCode() != 200 || !data.path("success").asBoolean())
      throw new IllegalArgumentException(data.path("errorMsg").asText("查询失败"));
    return data.path("data");
  }
}
