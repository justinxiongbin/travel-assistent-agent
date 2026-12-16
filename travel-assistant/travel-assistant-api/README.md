# Android 游客服务

[travel-assistant-api](src/main/java/com/yq/travel/api/ApiApplication.java) 是独立的 Java 17 / Spring Boot 4 服务（默认 8001）。[biz](../travel-assistant-biz/) 管理游客账号、工作区及事务；[Agent](../travel-assistant-agent/src/main/java/com/yq/travel/agent/planning/TravelAgent.java) 随本进程加载，不另开端口。无需启动管理后端或预置目的地、景点、攻略。Android 用户须以用户名和密码登录，不能使用后台令牌。

## 启动与实网检查

1. 参照[数据库说明](../../docs/database/README.md)配置已有业务库，**不要重放已执行的脚本**。旧库仅在缺少 `travel_user.avatar` 时补[头像增量](../../docs/database/travel-user-avatar.sql)，新库已包含该列。设置 JDK 17、Maven 3.9、PowerShell 7。下列命令在仓库根目录执行，使用 MySQL 5.7 配置。
2. 在 `travel-assistant/.env.local` 中按[模板](../.env.example)配置以下变量，不要提交文件。两个 `run-dev.ps1` 脚本只给各自的子进程传值，同名环境变量优先；用 IDEA 启动时要为两个进程分别注入环境变量，编辑文件后重启。

| 进程 | 变量和用途 |
| --- | --- |
| 游客 API | `TRAVEL_ASSISTANT_DB_URL`、`TRAVEL_ASSISTANT_DB_USERNAME`、`TRAVEL_ASSISTANT_DB_PASSWORD` 用于工作区和资料读取。 |
| 游客 API | `TRAVEL_ASSISTANT_AI_MODEL=openai` 表示 OpenAI 兼容协议；填写同一聊天服务的 `TRAVEL_ASSISTANT_AI_BASE_URL`（含所需的 /v1 等前缀，不含 /chat/completions）、`TRAVEL_ASSISTANT_AI_API_KEY` 和 `TRAVEL_ASSISTANT_AI_CHAT_MODEL`。模型和网关需支持 OpenAI 兼容的 `tools`/`tool_calls`、`role=tool`、流式工具参数以及行程排序的 `response_format: json_schema`。仅能返回聊天文本不足以完成规划。聊天和向量服务的凭据不互相代用。 |
| 游客 API（8001） | `TRAVEL_ASSISTANT_AMAP_WEB_KEY`（高德 **Web 服务** Key，不是 Android SDK Key）用于高德官方 MCP 和地图 Web API。检查行政区域查询、POI 搜索 2.0、步行/驾车路径规划 2.0、静态地图的权限和配额。 |
| 天气 MCP（8002） | 仅此进程按[配置说明](../travel-assistant-mcp-server/README.md)设置和风天气独立 API Host、开发者 ID、项目 ID、凭据 ID、Ed25519 私钥路径（`TRAVEL_ASSISTANT_QWEATHER_*`）。8001 和 Android 均不持有天气凭据。 |
| 可选 | `TRAVEL_ASSISTANT_VISITOR_AI_ENABLED=false` 关闭联网问答。按模板独立配置 Qdrant 与向量模型后可检索[已导入的 FAQ 和攻略](../../docs/data/导入开发库.md)。 |

3. 先在终端一启动[天气 MCP](../travel-assistant-mcp-server/README.md)，默认只监听本机 8002。更换服务地址时同步设置 API 的 `TRAVEL_ASSISTANT_MCP_URL`（含 `/mcp`）。

```powershell
pwsh -NoProfile -File ./travel-assistant/travel-assistant-mcp-server/run-dev.ps1
```

API 脚本默认先清理 Agent 和 API 的旧编译产物再构建，不清理后台和 biz。`-SkipBuild` 只复用现有产物，改动源码或依赖后不要使用；实网自检还需要先用 `-CheckLive` 或 `-CheckAmapMcp` 构建测试类路径。

4. 终端二**可选实网自检**：可能计费。先通过 8002 核验大理市五天后的预报、`和风天气 · 预报` 来源及随附的归因信息，再检查公开地名“泉州市开元寺和西街”一日游、真实地图路段和底图。使用 H2 内存库中的测试账号，不监听 8001，不读取业务库或向量库。任何一项失败都会停止；先排查提示的服务，不要反复请求。

```powershell
pwsh -NoProfile -File ./travel-assistant/travel-assistant-api/run-dev.ps1 -CheckLive
```

**只验证高德官方 MCP**（与上面的检查二选一）：仅需 `TRAVEL_ASSISTANT_AMAP_WEB_KEY`，不用配置模型、数据库或启动天气进程。下列命令会使用高德配额，查询长沙公开地点、营业资料、周边和公交，在独立 H2 账号内保存两站行程并实际生成专属地图与导航链接。只核查链接，不启动手机应用。

```powershell
pwsh -NoProfile -File ./travel-assistant/travel-assistant-api/run-dev.ps1 -CheckAmapMcp
```

官方服务使用 [Streamable HTTP](https://lbs.amap.com/api/mcp-server/gettingstarted)。首次使用时由 AgentScope 握手、发现工具，复用结果。`TRAVEL_ASSISTANT_MCP_URL` 仍只用于本机天气服务。不要把 Key、MCP 完整地址或唤端链接写入日志。

若高德地图日志出现 `infocode=10009`，说明 Key 绑定的平台不匹配。请在[高德控制台](https://console.amap.com/dev/key/app)选择应用 → 添加 Key → **Web 服务**，不能选 Web 端（JS API）或 Android。更新 `TRAVEL_ASSISTANT_AMAP_WEB_KEY` 只需重启游客 API；更新 `TRAVEL_ASSISTANT_QWEATHER_*` 只需重启天气 MCP。均无需重新打包 APK。其他高德编码按[高德错误码说明](https://lbs.amap.com/api/webservice/guide/tools/info)核对。

5. 启动正常游客服务。默认地址 `127.0.0.1:8001`（可用 `TRAVEL_ASSISTANT_API_ADDRESS`、`TRAVEL_ASSISTANT_API_PORT` 修改）。未认证访问 `GET /api/v1/workspace` 返回 401。模拟器调试包访问 `http://10.0.2.2:8001/api/v1`，详见 [Android 说明](../travel-assistant-android/README.md)。正式部署请使用 HTTPS。

```powershell
pwsh -NoProfile -File ./travel-assistant/travel-assistant-api/run-dev.ps1
```

## 如何核对一次真实请求

参见[对话 API → HarnessAgent 执行流程与源码断点](../../docs/对话请求代码流程图.md)和 [planTrip 内部流程图](../../docs/diagrams/agent-plan-trip.svg)。以下为开发环境日志示例，省略了时间和追踪号：

```text
游客请求开始，方法=POST，路径=/api/v1/chat/stream，入参={version=7, questionLength=5, question=长沙玩两天, regenerate=false, aiConsent=true}
游客请求开始，方法=POST，路径=/api/v1/workspace/command，入参={version=7, action=commit}
工作区事务提交完成，版本=8，耗时12ms
```

控制器执行前记录匹配的接口路径和白名单字段，不输出认证头、账号凭据、预览标识、地图坐标或原始请求体。参数绑定失败时标记 `入参=未解析`。默认配置为 `dev`；仅在 `dev` 且未同时激活 `prod` 时默认显示问题摘要，最多 120 个 Unicode 码点，命中手机号、密码、链接等特征时整条隐藏。规则不能识别所有个人信息，处理真实用户数据时请设置 `TRAVEL_ASSISTANT_API_LOG_QUESTION=false` 并重启 API，问题只记录长度。

1. 模拟器发送问题后，在 API 控制台按 `路径=/api/v1/chat/stream` 查找 `游客请求开始`，复制该行的 `traceId`（也是 HTTP 响应头 `X-Trace-Id`）。Agent 与 API 在同一进程。每个请求独立编号，后续 `commit`、`saveDraft` 是新的请求，需确认各自的事务提交日志。
2. 在 API 日志中按 `第1次调用模型【识别用户意图】` → `第1次模型回复` → `开始执行天气 MCP 工具` 或 `开始执行本地工具` → 后续模型调用或工具直返 → `Agent 答复已核验` 查询。同一次提问共用序号，主对话与行程编排仍各自限制调用次数。仅自建天气 MCP 收到 `_meta.traceId`，可用同一追踪号查天气服务日志。高德官方远程 MCP（`maps_*`）及高德 Web API 在各自调用方记录，两者不是同一服务。
3. 如果攻略检索降级，按 Embedding、Qdrant（FAQ / 文档）、MySQL 核验顺序排查。大请求在约 9 秒超时的小包网络可在本机 `.env.local` 设置 `TRAVEL_ASSISTANT_STORAGE_WRITE_SIZE=768` 并重启，核对启动行 `分段写入已开启` 和查询日志里的 HTTP 状态、耗时。没有候选不等于请求失败。
4. 单次模型调用、工具执行、外层 Agent 的时间预算分别为 48、105、120 秒。Android 读取和整次调用的超时分别为 135、150 秒。服务端生成超时返回 `B0100`，未建流时 HTTP 504、已建流时为 SSE `error`。不因网络失败自动重发模型请求。

### 如何看每次模型收发

按同一 `traceId` 查看 [ModelCallLog](../travel-assistant-agent/src/main/java/com/yq/travel/agent/planning/ModelCallLog.java) 的成对日志。以下是命中攻略文档的简化示例，省略系统提示、工具定义和部分上下文：

```text
第1次调用模型【识别用户意图】：{"messages":[{"role":"USER","content":{"question":"长沙攻略"}}]}
第1次模型回复【识别用户意图】：{"role":"ASSISTANT","tool_calls":[{"name":"searchGuide","arguments":{"city":"长沙"}}]}，耗时35ms
知识库命中【RAG文档】：文档ID=10，分片ID=9，文档名=参观指南.md，位置=第4段，来源=馆方公告 [链接已隐藏]，片段=提前预约
第2次调用模型【带RAG知识】：{"messages":[{"role":"TOOL","tool_results":[{"name":"searchGuide","content":"提前预约","source":"参观指南.md · 第4段 · 馆方公告 [链接已隐藏]","contentLength":4}]}]}
第2次模型回复【带RAG知识】：{"role":"ASSISTANT","content":"建议提前预约。"}，耗时28ms
```

- **看检索结果**：按同一 `traceId` 搜 `知识库命中【精确FAQ】` 或 `知识库命中【相似FAQ】` 查看标准问题和答案，搜 `知识库命中【RAG文档】` 查看文档、分片和正文。[KnowledgeService](../travel-assistant-agent/src/main/java/com/yq/travel/agent/knowledge/KnowledgeService.java) 只记录回库核验通过、实际采用的第一条资料，不把向量候选当作命中。精确 FAQ 直接返回；相似 FAQ 命中后不再查文档。
- **看模型输入**：找 `第2次调用模型` 而不是 `第2次模型回复`。在 `messages` 中找到 `role=TOOL` 的 `searchGuide` 结果。`content` 是正文，`source` 是出处，`contentLength` 是脱敏前的正文字符数。日志将正文和来源分开显示，链接、长号码等会被遮盖；这些操作不改变实际发给模型的工具结果。模型回复是生成的答案，不一定复述原文。
- 首次对话可直接回答或选择工具，标签表示该次请求的用途，不是额外的分类请求。流式回复合并后只记一次。失败或取消沿用原编号，不打印异常原文。
- `searchGuide` 根据实际结果区分 `带RAG知识`、`带FAQ知识`、`带高德地点结果`、`攻略检索未命中`。精确 FAQ 在调用模型前命中时不编号。天气等工具直接返回时，结果单列，不算作下一次模型回复。
- `planTrip` 内部的每一批 `行程结构化编排` 和可能的 `纠正行程结构化结果` 都按实际调用顺序递增。看 `requiredDays` 区分批次。编号只统计对话和编排模型请求，不把 Embedding、向量检索、地图或 MCP 调用算作新一轮。
- 仅 `dev` 环境默认开启明细。在 `.env.local` 设置 `TRAVEL_ASSISTANT_API_LOG_MODEL_DETAILS=false` 可只保留用途、模型、工具名、内容长度、检索状态和耗时等摘要。`TRAVEL_ASSISTANT_API_LOG_QUESTION=false` 也会同时关闭模型和知识库命中明细；激活 `prod` 时强制关闭。配置变更需要重新启动游客 API。
- 记录的是 AgentScope 调用层的参数和结果，不是 HTTP 原始报文。排除请求头、内部推理和元数据；隐藏凭据、精确坐标、偏好等字段，单个文本最多 8192 个字符，单条数据最多 32768 个字符，超出会标记截断。明细可能包含用户问题、历史消息及检索原文，规则不能识别全部个人信息，使用真实用户资料时请关闭明细并限制日志访问。

### 为什么有时查天气却没有 MCP 日志

| 同一追踪号下的日志 | 说明 |
| --- | --- |
| `开始执行天气 MCP 工具 getWeatherForecastRange（查询天气）` | 模型已选择区间预报，尚未发送 `tools/call`。`day` 指行程第几天，`days` 指连续预报天数。 |
| `超出预报范围`、`未调用远程天气 MCP` | 本地日期检查已结束。例如北京时间 2026-12-14 可查 14–23 日，询问大理 19 日的预报会尝试查询，24 日则提示最早在 15 日再查。按行程天次查预报须先确定出发日；询问近期天气则从北京时间今天起查。 |
| `复用本轮缓存` | 本次对话已查过，含无可用结果的情况，不重复调用远程服务。 |
| `准备远程天气 MCP 客户端` | 首次进入已授权对话时先握手并执行 `tools/list`。这不是查询天气，后续对话复用发现结果。 |
| `开始执行远程天气 MCP 工具` | 此时才发送 `tools/call`。实况用 `getWeather`，单日用 `getWeatherForecast`，连续多日用 `getWeatherForecastRange(city, date, days)`。 |
| `getWeatherForecastRange（连续7天预报）` → `多日天气核验完成` → `结束原因=工具直接返回` | “最近 7 天”只调用一次区间工具，逐项核验 `daily`，直接返回逐日答复。若仍逐日调用或提示缺少工具，检查 8001 和 8002 是否均已升级。 |
| `执行失败`、`公报校验失败` 或 `未取得有效公报` | 查看失败阶段、原因与异常类型。例如握手连接失败、上游没有目标日期的预报、公报过期。已发出工具调用时再查天气服务端日志。 |
| `天气服务尚未配置` | 检查 8002 的和风天气五项配置和私钥读取权限；修改高德 Key 不会恢复天气。 |
| `未能唯一确定查询地区` | 核实省、市或区县全名。定位冲突时不选第一条，不用其他城市或模型猜测的天气代替。 |

`耗时5ms` 表示该步骤用时 5 毫秒，外层耗时已包含内部步骤，不要累加。流已建立后，HTTP 200 不能代表查到了天气。

## 生成与降级规则

- 本地精确 FAQ（含已录入的相似问法）不依赖外部服务。其余问答要求服务端允许联网且本轮请求携带 `aiConsent=true`。Android 在用户主动发送、重试或重新生成时提交该标记，不保存长期授权。[AgentScope Java HarnessAgent](../travel-assistant-agent/src/main/java/com/yq/travel/agent/planning/HarnessRunner.java) 仅接收问题、本会话近期上下文、当前行程必要字段及开启的偏好。聊天模型缺失或无法响应时明确提示，不切回固定城市或规则行程。
- 规划至少需要目的地、人数及天数。日期、预算可不填。模型负责编排，高德负责解析行政区和[地点](https://lbs.amap.com/api/webservice/guide/api-advanced/newpoisearch)，服务端校验候选编号、时段和费用。同日相邻站点按高德[路径规划](https://lbs.amap.com/api/webservice/guide/api/newroute)返回距离、耗时和可用折线；未查到不虚构。无唯一目的地或没有候选时要求补充信息。
- 天气 MCP 向和风天气[搜索国内城市](https://dev.qweather.com/docs/api/geoapi/city-lookup/)，用临时经纬度查询[实况](https://dev.qweather.com/docs/api/weather/weather-current/)或[每日预报](https://dev.qweather.com/docs/api/weather/weather-daily-forecast/)。预报设置 `days=10`、`localTime=true`，请求北京时间今天至 9 天后，以实际返回的目标日为准。`reportedAt` 对实况是观测时间，对预报是该公报首次获取的时间，不能当作发布时间。当前实况不能替代当日预报。
- 天气使用 AgentScope 原生 `Toolkit.registerMcpClient`，只注册服务端实际发现、声明只读且在白名单内的三个天气工具。发现失败时保留其他业务工具。高德 MCP 仍通过本地业务工具调用，不向模型开放整套第三方工具。
- 单独查天气时由模型直接选择远程工具。本轮适配器负责补全城市、换算行程天次和核验公报，中间件在结果可用后直接结束推理，不逐日请求模型或触发改程。“最近 7 天”从今天起查七日，“最近这几天”默认三日；指定区间需全部落在预报窗口内。规划只批量查询行程日期与窗口的交集，无出发日或缺预报不阻断普通规划。只有用户明确要求按雨改程且目标日预报提示降雨，才提出条件改程。
- 费用为整数元估算，不是实时售价。未知单价为 null，不按免费计算。往返大交通不计入。改程只产生建议，待用户确认才替换原安排。

## 契约

所有路径以前缀 `/api/v1` 开始。注册和登录均使用 UTF-8 JSON（`Content-Type: application/json`）。**仅注册和登录无需令牌**，其余接口必须提供 `Authorization: Bearer <token>`。保留 HTTP 状态码并按下方契约返回错误。401 重新登录，403 未授权联网或账号停用，409 核对重名或重新获取工作区，429 请稍后重试。登录令牌有效期 30 天；密码随机盐 PBKDF2，服务端只存令牌摘要。退出只撤销当前令牌，后台停用使该账号全部令牌失效。

旧版匿名身份申请接口已移除。旧匿名凭证访问工作区时返回 401，即使尚未过期也不能继续使用。历史匿名数据不删除、不迁移、不并入个人账号。

**注册三项均必填**：`username`、`password`、`nickname`。用户名与昵称去首尾空白后均为 1–64 个字符，不含控制字符；用户名忽略大小写判重，不能以 `guest_` 开头。密码 8–128 个字符，不能全为空白。

注册请求不包含头像，服务端不写入 `travel_user.avatar`。保留该列以读取旧账号已有头像。响应中的 `user.avatar` 为不带前缀的 Base64 JPEG，没有头像时为 `null`。

普通 JSON 和 SSE 每个 `data:` 行使用 Backend 的 [Result<T>](../travel-assistant-biz/src/main/java/com/yq/travel/framework/arch/contract/Result.java)。以字符串 `code` 判断业务成功，不能只看 HTTP 200；成功取 `data`，失败提示取 `msg`。下面是成功的预览事件与失效令牌响应，分别对应已建流和建流前两种情况：

```text
event: status
data: {"code":"00000","data":{"message":"正在查找旅行资料"},"msg":"成功"}

HTTP 401
{"code":"A0230","data":null,"msg":"登录已失效，请重新登录"}
```

已建流的 `error` 事件为失败的 `Result<Void>`，不再发送 `reply`。图片成功同 Backend 下载接口，不转 Base64；图片失败仍返回 JSON。工作区是一个版本快照，不是分页查询；新增分页或独立列表使用 [PageResult<T>](../travel-assistant-biz/src/main/java/com/yq/travel/framework/arch/contract/PageResult.java)。旧版裸 JSON 的 Android 客户端需同步更新。

| 方法与路径 | 请求 | 成功时的 data 或传输内容 |
| --- | --- | --- |
| POST /auth/register | JSON：`{"username":"旅行者","password":"自行设置的密码示例","nickname":"小游"}` | `{token,user:{id,username,nickname,avatar}}`，注册成功即登录 |
| POST /auth/login | JSON：`{"username":"旅行者","password":"自行设置的密码示例"}` | `{token,user:{id,username,nickname,avatar}}` |
| POST /auth/logout | `{}` | `null` |
| GET /workspace | 无 | `{version,user,workspace}`，工作区包含会话、草稿、已保存行程、记忆开关及偏好 |
| POST /chat/preview | `{"version":0,"question":"两个人去泉州玩三天","regenerate":false,"aiConsent":true}` | `{previewId,reply}`，不写工作区 |
| POST /chat/stream | 同上，`Accept: text/event-stream` | status 表示进度；delta 返回流式文字。过程进度即时发送；正文等最终轮完成并通过核验后才分段发送，不透传中间推理或工具参数。reply 是最终预览，收到 error 或断线不提交。 |
| GET /map/static | longitude、latitude（GCJ-02），zoom（3–17），width、height（128–900） | [高德静态底图](https://lbs.amap.com/api/webservice/guide/api/staticmaps) 原始 PNG/JPEG；不缓存，失败不影响时间轴 |
| POST /map/personal | JSON：`tripId`、`revision`、`aiConsent:true` | 仅限本人已保存行程，传每日地点名称、编号和坐标。返回 `data.url`，仅可用于高德个人地图。 |
| POST /map/navigation | 同上，增加 `visitIndex`（整趟行程 visits 的零基索引，不按天重置） | 只发目标坐标，返回 `data.url`，仅可用于高德导航。 |
| POST /workspace/command | `{"version":0,"action":"commit","previewId":"上一步返回的标识"}` | 同 GET /workspace，返回变更后版本和数据 |

操作均携带最近一次响应的 `version`，不接受整份客户端工作区。收到超时或冲突先读当前记录，不能盲目重放。会话和行程均使用本人范围的字符串 ID。

| action | 附加字段 |
| --- | --- |
| start | 可选 `tripId`；不指定表示空对话，旧提案失效 |
| selectChat / deleteChat | `id` 会话标识 |
| commit | `previewId`，5 分钟内、同一账号同一版本才能提交；停止回答不提交 |
| saveDraft | `name`、可选 `startDate`；省略沿用草稿，显式 null 表示待定 |
| rename / reschedule / deleteTrip | `id` 行程标识；改名还带 `name`，改期还带 `startDate`（YYYY-MM-DD 或 null） |
| updateRoute | `id`、`origin`、`returnPoint`、`stay`；后三项可为 null |
| decide | `accept` 布尔值，仅当前有效改程建议可确认或取消，提交建议后 30 分钟内有效 |
| memory / preferences | 切换 `enabled` 布尔值，或提交去重后的 `preferences` 字符串数组 |

**部署边界**：当前为单实例、工作区整量读取。短期预览只放进程内，重启后请重新提问，不影响已提交历史。上线扩容前需拆分历史分页、集中短期预览与频率控制。工具只使用服务器接受的操作，不根据外部模型文本直接保存、删除、改期或改价。

## 验证

- `mvn -f travel-assistant/pom.xml -Pmysql57 -pl travel-assistant-api -am test` 使用 H2 验证隔离、令牌撤销、日期待定、费用、版本冲突和事务回滚，不操作真实游客。
- 不接开发库的 [Android 联调](../travel-assistant-android/README.md)：在 IDEA 中用 API 测试类路径运行 [FixtureTestServer](src/test/java/com/yq/travel/api/FixtureTestServer.java)，绑定 `127.0.0.1:18001`，使用 H2 内存库和仅测试类路径可用的回环 HTTP 服务验证 Harness 的流式工具调用、结构化排序、高德响应解析及 Android 协议，不访问实网。
- [开发库检查](src/test/java/com/yq/travel/api/ConnectionProbeTestTool.java)不会由 Maven 测试自动执行。仅限具备临时表权限的专用开发库，须配置数据库、聊天模型、高德环境变量并启动可用的天气 MCP 服务，并在测试类路径下显式传入 `--temporary-tables`。工具以非 Web 的 `probe` 配置启动，使用单个禁止重连的数据库连接，核对临时表后才写入游客数据，最后回滚事务并关闭连接。联调会查询已导入的公开资料并调用配置的向量、模型和天气服务。
