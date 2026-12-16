# 旅游天气 MCP 服务

独立的 Java 17 / Spring Boot 4 / Spring AI 2.0.3 服务。[游客 API](../travel-assistant-api/README.md) 通过 AgentScope Java 2.0.5 的 [MCP 客户端](../travel-assistant-agent/src/main/java/com/yq/travel/agent/weather/WeatherTools.java)查询天气。天气工具的业务参数限于目的地、日期和连续天数，直接请求和风天气，不访问游客数据库。Android 不直接连接此服务或天气供应商。

[Spring AI Starter](https://docs.spring.io/spring-ai/reference/2.0/api/mcp/mcp-stateless-server-boot-starter-docs.html) 负责初始化、工具发现和 JSON-RPC 响应。[WeatherTools](src/main/java/com/yq/travel/mcp/tool/weather/WeatherTools.java) 用 `@McpTool` 发布三个只读工具，日期校验通过后交给 [WeatherServiceImpl](src/main/java/com/yq/travel/mcp/service/weather/impl/WeatherServiceImpl.java) 定位并核验天气公报。`/mcp` 属于框架协议，不再包游客 API 的 `Result<T>`。

## 免费额度与接口

按和风天气[官方定价](https://dev.qweather.com/docs/finance/pricing/)，同一账号的天气预报、GeoAPI 等“天气和基础服务”**每自然月合计前 50,000 次请求免费**，不是每个接口各 50,000 次。一次未命中缓存的查天气通常需要先搜城市，再查实况或预报，共两次请求。MCP **没有设置调用次数上限**；免费额度用完不会自动停止，[超额按量后付费](https://dev.qweather.com/docs/finance/billing-and-payment/)。请在和风天气控制台关注账号总用量。

[QWeatherClient](src/main/java/com/yq/travel/mcp/service/weather/impl/QWeatherClient.java) 仅向该账号的独立 API Host 发起 HTTPS GET 请求。用户或模型不能指定上游地址。先唯一匹配国内城市，再用定位返回的经纬度请求天气，天气路径中**纬度在前、经度在后**。

| 用途 | 路径及关键参数 |
| --- | --- |
| [国内城市或区县中文名搜索](https://dev.qweather.com/docs/api/geoapi/city-lookup/) | `/geo/v2/city/lookup` |
| [当日实况](https://dev.qweather.com/docs/api/weather/weather-current/) | `/weather/v1/current/{latitude}/{longitude}` |
| [每日预报](https://dev.qweather.com/docs/api/weather/weather-daily-forecast/) | `/weather/v1/daily/{latitude}/{longitude}?days=10&localTime=true&lang=zh` |

## 配置和风天气

只需给天气 MCP（8002）配置。项目使用 [Ed25519 JWT 身份认证](https://dev.qweather.com/docs/configuration/authentication/)，不使用 API KEY，也不复用高德 Key。缺少凭据时仍可启动和发现工具，查询结果为 `UNAVAILABLE`，不会返回模拟天气。

### 1. 创建项目并查看账号信息

在[和风天气控制台](https://console.qweather.com/)注册或登录，进入「项目管理」[创建项目](https://dev.qweather.com/docs/configuration/project-and-key/)，记录项目 ID。已有项目可直接使用。在「设置」查看开发者 ID 和[独立 API Host](https://dev.qweather.com/docs/configuration/api-host/)。只复制域名，不带 `https://`、端口、路径或尾部斜杠；不要使用公共域名或其他账号的 Host。

### 2. 在本机准备 Ed25519 密钥对

如果已有此项目的 JWT 凭据和配套私钥，请直接复用并跳至第 4 步。首次创建时，可在本机安装了 OpenSSL 3 的 PowerShell 中执行以下命令。密钥对放在仓库之外的 `%LOCALAPPDATA%\TravelAssistant\QWeather`；若任一文件存在，脚本会停止，**不要直接覆盖或删除原密钥**。

```powershell
& {
    $ErrorActionPreference = 'Stop'
    $dir = Join-Path $env:LOCALAPPDATA 'TravelAssistant\QWeather'
    $private = Join-Path $dir 'ed25519-private.pem'
    $public = Join-Path $dir 'ed25519-public.pem'
    if ((Test-Path -LiteralPath $private) -or (Test-Path -LiteralPath $public)) {
        throw '已存在密钥文件，请核对并复用原凭据，或另选空目录。'
    }
    New-Item -Path $dir -ItemType Directory -Force | Out-Null
    openssl genpkey -algorithm ED25519 -out $private
    if ($LASTEXITCODE -ne 0) { throw '生成私钥失败。' }
    openssl pkey -in $private -pubout -out $public
    if ($LASTEXITCODE -ne 0) { throw '导出公钥失败。' }
    Write-Output "私钥文件路径：$private"
    Write-Output "公钥文件路径：$public"
}
```

私钥是未加密的 PKCS#8 PEM 文件（首行为 `-----BEGIN PRIVATE KEY-----`），请限制为本机运行 MCP 的账号可读。不要把私钥内容写入配置、交给模型、上传到控制台或提交到仓库。

### 3. 只上传公钥

在「项目管理」打开目标项目 →「添加凭据」→ 选择「JSON Web Token」并命名。粘贴 `ed25519-public.pem` 的完整内容（含 `BEGIN PUBLIC KEY` 和 `END PUBLIC KEY` 两行）。在「指定 API」中只选 **GeoAPI** 和 **天气预报**，无需授予控制台权限。保存后记录**凭据 ID**。公钥指纹、项目 ID、开发者 ID 与凭据 ID 不能互换。

### 4. 注入天气 MCP 的五项配置

在本机 `travel-assistant/.env.local` 中逐项填写（勿提交，不覆盖原有其他配置）。下列占位文字均要替换；私钥路径使用上一步打印的**绝对路径**，不要直接填 `%LOCALAPPDATA%`、`$env:LOCALAPPDATA` 或私钥正文。

```dotenv
TRAVEL_ASSISTANT_QWEATHER_HOST=<设置中的独立API域名>
TRAVEL_ASSISTANT_QWEATHER_DEVELOPER_ID=<开发者ID>
TRAVEL_ASSISTANT_QWEATHER_PROJECT_ID=<项目ID>
TRAVEL_ASSISTANT_QWEATHER_KEY_ID=<JWT凭据ID>
TRAVEL_ASSISTANT_QWEATHER_PRIVATE_KEY_PATH=<ed25519-private.pem的绝对路径>
```

开发者 ID 是 `Q` 开头的 10 位字母数字串，对应 JWT 的 `iss`；项目 ID 对应 `sub`；凭据 ID 对应 `kid`。服务端使用 [QWeatherToken](src/main/java/com/yq/travel/mcp/service/weather/impl/QWeatherToken.java) 与 jose4j 按需签发并复用 15 分钟有效的 Ed25519 JWT，过期前 1 分钟开始在下次调用时自动换签。通过 `Authorization: Bearer` 请求头发送，不需要手工生成或粘贴令牌。

## 构建和启动

启动类为 [McpServerApplication](src/main/java/com/yq/travel/mcp/McpServerApplication.java)，配置见 [application.yml](src/main/resources/application.yml)。设置 `JAVA_HOME` 指向 JDK 17，在仓库根目录执行：

```powershell
pwsh -File travel-assistant/travel-assistant-mcp-server/run-dev.ps1
```

脚本默认只清理本模块的旧编译产物并重新打包。`-SkipBuild` 仅用于复用已经验证过的当前版本 JAR。脚本只向 Java 子进程传入上面五项和风天气配置及下表两项 MCP 项目配置，同名进程环境变量优先，不修改系统设置。在 IDEA 或直接用 `java -jar` 启动时，请在 MCP 的运行配置中单独注入这五项变量，Spring Boot 不会自动读取 `.env.local`。修改凭据后重启天气 MCP。

| 进程的环境变量 | 默认值 | 说明 |
| --- | --- | --- |
| `TRAVEL_ASSISTANT_MCP_ADDRESS` | `127.0.0.1` | 监听地址。仅限受信任的服务间调用，拒绝带 `Origin` 的浏览器请求；未提供公网身份认证，勿直接暴露到公网。 |
| `TRAVEL_ASSISTANT_MCP_PORT` | `8002` | 服务端口。更改后，需同步调整 API 进程的 `TRAVEL_ASSISTANT_MCP_URL`（默认 `http://127.0.0.1:8002/mcp`）。 |

## 验证工具

配置真实凭据后，下面的 `tools/call` 会使用和风天气配额。未配置时可检查工具发现和不可用提示，不代表已经取得真实天气。

采用 MCP [Streamable HTTP](https://modelcontextprotocol.io/specification/2025-06-18/basic/transports) 协议的无会话 JSON 响应模式：`POST /mcp`。不提供服务端主动推送，`GET /mcp` 返回 405。先完成[初始化](https://modelcontextprotocol.io/specification/2025-06-18/basic/lifecycle)，再[发现与调用工具](https://modelcontextprotocol.io/specification/2025-06-18/server/tools)。示例使用第二个 PowerShell 终端，按初始化协商的版本发送后续请求。[自 2025-06-18 起](https://modelcontextprotocol.io/specification/2025-06-18/changelog)不再支持批量 JSON-RPC，请逐条调用：

```powershell
$mcpHeaders = @{Accept='application/json, text/event-stream'}
function Invoke-TravelMcp([hashtable]$Message) {
    $Message.jsonrpc = '2.0'
    $json = $Message | ConvertTo-Json -Depth 8 -Compress
    Invoke-RestMethod -Uri 'http://127.0.0.1:8002/mcp' -Method Post `
        -Headers $mcpHeaders `
        -ContentType 'application/json; charset=utf-8' -Body ([Text.Encoding]::UTF8.GetBytes($json))
}
$init = Invoke-TravelMcp @{id=1; method='initialize'; params=@{
    protocolVersion='2025-06-18'; capabilities=@{}; clientInfo=@{name='local-check'; version='1'}
}}
$mcpHeaders['MCP-Protocol-Version'] = $init.result.protocolVersion
Invoke-TravelMcp @{method='notifications/initialized'}
(Invoke-TravelMcp @{id=2; method='tools/list'}).result.tools
$today = [TimeZoneInfo]::ConvertTimeBySystemTimeZoneId([DateTimeOffset]::UtcNow, 'China Standard Time')
$tripDate = $today.AddDays(5).ToString('yyyy-MM-dd')
$response = Invoke-TravelMcp @{id=3; method='tools/call'; params=@{
    name='getWeatherForecast'; arguments=@{city='大理市'; date=$tripDate}
}}
$response.result.content[0].text | ConvertFrom-Json
$live = Invoke-TravelMcp @{id=4; method='tools/call'; params=@{
    name='getWeather'; arguments=@{city='大理市'}
}}
$live.result.content[0].text | ConvertFrom-Json
$week = Invoke-TravelMcp @{id=5; method='tools/call'; params=@{
    name='getWeatherForecastRange'; arguments=@{city='长沙市'; date=$today.ToString('yyyy-MM-dd'); days=7}
}}
($week.result.content[0].text | ConvertFrom-Json).daily
```

- `city` 填国内城市或区县中文名，不使用行政区划代码或经纬度。重名时请带上级区划，如 `北京市朝阳区`、`江苏省徐州市鼓楼区`。平台返回结果不能唯一确定该地区时停止查询，不猜测。
- 所有日期均以北京时间为准。`getWeather` 查询当日实况，可省略 `date`；`getWeatherForecast` 必须提供 `date`（`YYYY-MM-DD`）。预报窗口为今天至未来第 9 天（含今天共 10 天），按返回日期精确匹配，不取数组下标。真实覆盖取决于授权和当天公报。
- `getWeatherForecastRange(city, date, days)` 用一次 `tools/call` 查询连续预报，不是批量 JSON-RPC。`date` 为首日，`days` 为含首日的整数天数（1–10），整个区间必须在窗口内。七日示例只读取一份和风十日公报，不按天重新定位、请求或重试。
- 解析 `result.content[0].text` 后，实况和单日预报是单个天气对象，多日预报是含 `daily` 数组的对象，按首日起逐日排列且长度等于 `days`。每项包括 `city`、`date`、`forecast`、`simulated: false`、`source`、`description`、`reportedAt` 和 `rainy`。来源区分 `和风天气 · 实况` 与 `和风天气 · 预报`，并保留和风天气要求的[归因信息](https://dev.qweather.com/docs/terms/attribution/)（`metadata.attributions`）。`reportedAt` 对实况表示观测时间，对预报表示该公报首次获取时间，不是预报发布时间，缓存命中不刷新该时间。
- [WeatherBulletin](src/main/java/com/yq/travel/mcp/service/weather/impl/WeatherBulletin.java) 按目标日期核验预报，白天、夜间均要有可用数据。任一时段明确提示降雨即为 `RAIN`，均未提示降雨才是 `NO_RAIN`。实况、预报缓存分开，仅复用校验通过的天气公报，最长 3 分钟，上游要求更短时效或禁止缓存时按其要求处理。城市搜索结果和定位坐标不缓存。
- 城市未解析、缺少目标日预报、天气现象无法识别、实况过期、凭据错误或服务不可达时，对应日期返回 `UNAVAILABLE` 且 `rainy: null`。缺报项保留原位置，不判断晴雨，不用其他日期或城市替代。单日预报越界返回不可用；多日区间越界按参数错误处理。
- 通知成功返回 HTTP 202，无正文。未知方法和未知工具分别返回 JSON-RPC `-32601` 和 `-32602`。工具执行前后都要检查错误：先检查顶层 `error`，再检查 `result.isError`（如城市为空、预报缺日期或连续预报区间越界），两者都没有报错时才解析天气。请求体格式错误返回 HTTP 400，超过 16 KiB 返回 413，非 JSON 返回 415。

## 按链路排查天气

在服务控制台按游客 API 的 `traceId` 筛选。Agent 通过 `tools/call` 的 `params._meta.traceId` 传递标识，不属于工具的 `arguments`。仅接受 32 位小写十六进制字符串；握手、发现或未携带合法标识的独立请求显示 `traceId=-`。

- `MCP 收到请求` → `天气工具开始` → `调用本地天气服务` → `天气公报缓存` → `本地天气服务完成` → `天气工具完成` → `MCP 请求完成`。命中时重新核对日期和时效；未命中时依次核对和风天气城市搜索、实况或预报请求的 HTTP 状态与耗时。401 先检查独立 API Host、三个 ID 与私钥是否配套及系统时间是否准确；403 检查接口权限，429 检查请求频率。
- HTTP 200 仅表示 HTTP 正常返回。还需查看 JSON-RPC 错误码、工具是否失败，以及天气不可用的具体原因，如和风天气凭据未配置、同名地区无法唯一定位或无目标日预报。没有预报不代表晴天。若 API 显示 `未调用远程天气 MCP`，在该服务中不会有对应工具调用。
- 可以记录校验后的日期、服务端计算的预报范围和脱敏结果，不输出城市、经纬度、私钥、令牌、独立域名、原始参数、异常原文或天气正文；浏览器来源等在解析请求体前被拒绝的请求不读取链路标识。

## 自动验证

在仓库根目录执行 `mvn -f travel-assistant/pom.xml -pl travel-assistant-mcp-server -am test`，不需要真实和风天气凭据：

- [McpProtocolTest](src/test/java/com/yq/travel/mcp/McpProtocolTest.java)：用 MockMvc 校验工具定义、协议错误和请求边界。
- [WeatherMcpIntegrationTest](src/test/java/com/yq/travel/mcp/WeatherMcpIntegrationTest.java)：用 MCP SDK 客户端连接随机端口上的真实 Spring AI 服务，替换天气数据源。
- [QWeatherTest](src/test/java/com/yq/travel/mcp/service/weather/impl/QWeatherTest.java)：本机 HTTP 回环验证和风天气请求、定位、实况及多日预报只取一份公报。
- [WeatherBulletinTest](src/test/java/com/yq/travel/mcp/service/weather/impl/WeatherBulletinTest.java)：核验时间、目标日期和天气现象，避免将缺失数据判为无雨。
