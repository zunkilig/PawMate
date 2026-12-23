# PawMate MCP Server

独立 Java 17 进程，使用官方 MCP Java SDK 2.1.0 和 stdio。调用爪伴已有 HTTP 接口，提供三个只读工具。

| 工具 | 用途 |
|---|---|
| find_nearby_hospitals | 按坐标和医院类型查询附近 5 公里医院 |
| list_hospital_doctors | 查询医院医生、专长及职称 |
| list_available_slots | 查询未来 8 天可约时段，过滤满号、停诊及未开放专家号 |

在项目根目录执行以下命令构建两个独立 JAR。

```powershell
powershell -ExecutionPolicy Bypass -File scripts/build.ps1 -SkipTests -WithMcp
```

启动后端，在页面登录本地演示账号。开发者工具中查看登录响应，或从本人的 localStorage 读取 petcare.token，放入客户端环境变量 PAWMATE_TOKEN。令牌不写进仓库。

支持 MCP 的客户端可按以下示例配置。替换 YOUR_DEMO_TOKEN 后使用，默认后端为 http://127.0.0.1:18081。

```json
{
  "mcpServers": {
    "pawmate": {
      "command": "java",
      "args": ["-jar", "<PROJECT_ROOT>/tools/pawmate-mcp/target/pawmate-mcp-1.0.0.jar"],
      "env": {"PAWMATE_TOKEN": "YOUR_DEMO_TOKEN", "PAWMATE_BASE_URL": "http://127.0.0.1:18081"}
    }
  }
}
```

也可以在 MCP Inspector 的 stdio 配置里使用相同命令与环境变量。服务不内置模型，AI 客户端负责选择和组合工具。当前身份模型只用于单用户本机演示，不能将同一令牌的进程共享给多个用户。

自动验收直接与实际 SDK 进程通信。

```powershell
node tools/pawmate-mcp/smoke.cjs
node tools/pawmate-mcp/smoke.cjs --live
```

默认检查隔离 HTTP 服务，覆盖初始化、列出工具、三个查询、非法参数、日期越界、满号、登录过期和后端停机。live 模式会向已启动的本地演示后端申请账号 13800000002 的模拟验证码并登录，执行七项实际查询检查。不会发送短信，不提交预约。

参数不能指定任意用户、SQL 或请求 URL。结果采用字段白名单，排班 ID 为字符串，日期统一解释为北京时间。JAR 中的 SDK 使用 Jackson 3，HTTP 适配使用 Jackson 2，注解依赖显式锁定 2.21 以匹配 SDK。可通过 MCP Inspector 验证协议层，所附 smoke 脚本验证的是同一个 stdio 协议。

官方文档见 https://java.sdk.modelcontextprotocol.io/latest/server/ 和 https://modelcontextprotocol.io/docs/tools/inspector 。
