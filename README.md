# 智能旅游助手

智能旅游助手是一个面向 Android 用户的对话式旅行规划应用。用户可以分几次说清出行需求，查看按天安排的景点、路线和费用，再决定是否保存。运营人员通过 Web 后台维护常见问答和城市攻略。

> **示例**：「明天两个人去泉州玩两天，想看古建筑，总预算 2000 元。」
>
> 保存方案后继续问「第二天下午如果下雨，就换成室内景点」。助手会先核对目标日的预报；只有满足条件才提出调整，用户接受后才更新原行程。

[项目结构](#项目结构) · [对话流程](#一次对话如何生成行程) · [本地运行](#本地运行) · [管理后台](#首次使用旅游后台) · [开发文档](#开发文档)

## 主要功能

| 场景 | 可以做什么 |
| --- | --- |
| 多轮对话 | 登录后用文字或设备语音转文字提问，查看处理进度和回答。可搜索、继续或删除历史会话，按需开启个性化记忆，管理跨会话使用的出行偏好。 |
| 规划与改程 | 分次补充目的地、人数、天数、日期及总预算或人均预算。保存后可改名、改期、设置起终点和住宿备注，也可以只调整某一天或某个时段。 |
| 地图与费用 | 在行程详情中按天查看站点、路段和时间轴。可确认后导入高德地图或发起单站导航。费用按单价、数量和次数汇总，待核价项目单列，不计入小计。 |
| 旅行问答 | 查询景点资料、附近餐馆、市内公交、天气实况和连续多日预报。可核对回答所附的攻略或天气来源；单独查天气不会改变行程。 |
| 运营管理 | 维护常见问答、知识库与攻略文档、敏感词，测试检索效果；按角色权限管理游客账号、查看会话与行程摘要。 |

**使用边界**：费用是规划时的估算，不提供实时酒店报价、订票或支付。目的地取决于高德的地点覆盖，不限于已导入攻略的城市。天气或路线数据缺失时保留可用信息，不用模型猜测天气或用直线补齐路线。

## 项目结构

仓库包含两个客户端、三个可独立启动的 Java 服务和两个共享模块。Android 只连接游客 API，Web 只连接管理后端。**Agent 随游客 API 加载，不需要单独启动。**

```mermaid
flowchart LR
    App[Android 客户端] -->|JSON / SSE| API["游客 API :8001"]
    Web["Web 管理端 :3000"] --> Admin["管理后端 :8000"]
    API --> Agent["进程内 Agent"]
    Agent --> Model[聊天模型]
    Agent --> Amap[高德 MCP 与 Web API]
    Agent --> MCP["天气 MCP :8002"]
    MCP --> Weather[和风天气]
    API --> DB[(MySQL)]
    Admin --> DB
    Admin --> Stores[Redis 与 MinIO]
    Agent -.-> Search[Embedding 与 Qdrant]
    Admin -.-> Search
```

源码位于 [travel-assistant/](travel-assistant/)。[Maven 父工程](travel-assistant/pom.xml)聚合 5 个 Java 模块，统一使用 Java 17，根包为 `com.yq.travel`。Android 与 Web 分别用 Gradle 和 pnpm 构建。

| 模块 | 职责与代码入口 |
| --- | --- |
| [travel-assistant-android](travel-assistant/travel-assistant-android/README.md) | Kotlin、Jetpack Compose。[`TravelViewModel.kt`](travel-assistant/travel-assistant-android/app/src/main/java/com/yq/travel/android/TravelViewModel.kt) 管理界面状态，[`ui/`](travel-assistant/travel-assistant-android/app/src/main/java/com/yq/travel/android/ui/) 实现对话、行程和个人页，[`api/`](travel-assistant/travel-assistant-android/app/src/main/java/com/yq/travel/android/api/) 对接游客服务。 |
| [travel-assistant-api](travel-assistant/travel-assistant-api/README.md) | Spring Boot 4 游客服务，入口 [ApiApplication](travel-assistant/travel-assistant-api/src/main/java/com/yq/travel/api/ApiApplication.java)。负责注册登录、流式问答、工作区版本校验和行程事务。 |
| [travel-assistant-agent](travel-assistant/travel-assistant-agent/) | [`planning/`](travel-assistant/travel-assistant-agent/src/main/java/com/yq/travel/agent/planning/) 负责工具编排与行程校验；`knowledge/`、`amap/`、`weather/` 分别处理知识检索、地图和天气。 |
| [travel-assistant-mcp-server](travel-assistant/travel-assistant-mcp-server/README.md) | 独立的 Spring AI MCP 服务，入口 [McpServerApplication](travel-assistant/travel-assistant-mcp-server/src/main/java/com/yq/travel/mcp/McpServerApplication.java)。提供实况、单日及区间预报工具，集中处理和风天气认证与缓存。 |
| [travel-assistant-biz](travel-assistant/travel-assistant-biz/) | 共享业务模块。[`service/visitor/`](travel-assistant/travel-assistant-biz/src/main/java/com/yq/travel/service/visitor/) 管理账号、会话与行程，`entity/`、`dao/` 和 [MyBatis 映射](travel-assistant/travel-assistant-biz/src/main/resources/mybatis/mapper/) 定义数据结构和读写方式。 |
| [travel-assistant-backend](travel-assistant/travel-assistant-backend/) | Spring Boot 4 管理服务，入口 [BackendApplication](travel-assistant/travel-assistant-backend/src/main/java/com/yq/travel/backend/BackendApplication.java)。[旅游管理接口](travel-assistant/travel-assistant-backend/src/main/java/com/yq/travel/backend/controller/travel/)负责资料维护、索引管理和运营查询。 |
| [travel-assistant-admin-web](travel-assistant/travel-assistant-admin-web/) | Vue 3、TypeScript、Vite、Element Plus。旅游页面在 [`src/views/travel/`](travel-assistant/travel-assistant-admin-web/src/views/travel/)，请求封装在 [`src/api/travel/`](travel-assistant/travel-assistant-admin-web/src/api/travel/)。 |

## 一次对话如何生成行程

1. **接收问题。** Android 通过 [TravelApi.kt](travel-assistant/travel-assistant-android/app/src/main/java/com/yq/travel/android/api/TravelApi.kt) 请求 `POST /api/v1/chat/stream`。[AssistantController](travel-assistant/travel-assistant-api/src/main/java/com/yq/travel/api/controller/visitor/AssistantController.java) 建立 SSE 连接，服务层校验登录身份和工作区版本，读取会话、行程及偏好。
2. **选择回答方式。** [TravelAgent](travel-assistant/travel-assistant-agent/src/main/java/com/yq/travel/agent/planning/TravelAgent.java) 先查 MySQL 中已发布的 FAQ。精确命中时直接返回标准答案和来源，不调用模型。否则，在检查本轮联网授权和服务开关后，[HarnessRunner](travel-assistant/travel-assistant-agent/src/main/java/com/yq/travel/agent/planning/HarnessRunner.java) 通过 AgentScope Java 的 `HarnessAgent` 结合近期对话、已确认的条件和启用的偏好选择工具。
3. **按需调用工具。**
   - **问攻略**：`searchGuide` 通过 [KnowledgeService](travel-assistant/travel-assistant-agent/src/main/java/com/yq/travel/agent/knowledge/KnowledgeService.java) 做检索增强生成（RAG）。启用向量检索后，先从 Qdrant 查相似问答，再按需查同城攻略，候选结果回 MySQL 核验。没有匹配资料时，若城市和关键词明确，可转查高德地点。
   - **查天气**：[WeatherMcpSession](travel-assistant/travel-assistant-agent/src/main/java/com/yq/travel/agent/planning/WeatherMcpSession.java) 注册可用的只读 MCP 工具。连续多日预报由 `getWeatherForecastRange` 一次查询，核验后按日期返回。
   - **排行程**：[`planTrip`](travel-assistant/travel-assistant-agent/src/main/java/com/yq/travel/agent/planning/TravelPreviewTools.java) 先追问缺失的目的地、人数或天数。条件齐全后，模型从高德候选地点中编排行程，[ItineraryPlanner](travel-assistant/travel-assistant-agent/src/main/java/com/yq/travel/agent/planning/ItineraryPlanner.java) 校验站点和时段、核对路段并计算费用。
4. **先预览，再保存。** SSE 实时报告进度，正文经校验后才发给客户端。收到完整 `reply` 后，客户端通过[工作区命令](travel-assistant/travel-assistant-api/src/main/java/com/yq/travel/api/service/visitor/impl/VisitorApplicationServiceImpl.java)提交 `commit` 写入对话；取消或断流不提交。用户点保存时才执行 `saveDraft`，接受或拒绝改程建议时执行 `decide`。

[完整对话流程及异常分支](docs/对话请求代码流程图.md) · [行程编排流程图](docs/diagrams/agent-plan-trip.svg) · [如何跟踪一次请求](travel-assistant/travel-assistant-api/README.md#如何核对一次真实请求)

## 本地运行

| 想运行的部分 | 准备与启动顺序 |
| --- | --- |
| 只验证 Java 代码 | JDK 17、Maven 3.9，执行下方构建命令。测试使用 H2 和本地替身，无需业务库或真实服务密钥。 |
| Android 联网规划 | MySQL → 配置聊天模型和高德 Web 服务 → 按需启动天气 MCP → 游客 API → Android。无需启动管理后台，也不要求预先导入攻略。 |
| Web 运营后台 | MySQL、Redis、MinIO → 管理后端 → Web 管理端。后台账号和游客账号独立，无需启动游客 API。 |
| 语义检索（可选） | 同时为管理后端和游客 API 配置一致的 Embedding 与 Qdrant。由后台导入、索引资料，游客端按需检索。 |

### 构建 Java 服务

在仓库根目录执行：

```shell
mvn -f travel-assistant/pom.xml clean verify
```

MySQL 5.7 环境改用 `mvn -f travel-assistant/pom.xml -Pmysql57 clean verify`。切换驱动时不要复用旧 JAR。使用 IDEA 时按环境选择 Maven Profile 并重新加载项目，确保后台可以加载 `docs/data` 中的资料。默认不启用 Nacos。

### 准备数据库和本机配置

1. 新建空库按[数据库说明](docs/database/README.md)依次执行 [基础数据（脱敏）](docs/database/base-init-sanitized.sql)、[业务表](docs/database/business-schema.sql)和[游客接口增量](docs/database/android-api.sql)，完成后共 31 张表。已有库先核对结构并备份，**不要重放初始化脚本**。仅当旧库的 `travel_user` 缺少 `avatar` 时，才执行[头像增量](docs/database/travel-user-avatar.sql)。
2. 参考[环境变量模板](travel-assistant/.env.example)，将配置填入 `travel-assistant/.env.local`。数据库连接使用 `TRAVEL_ASSISTANT_DB_URL`、`TRAVEL_ASSISTANT_DB_USERNAME`、`TRAVEL_ASSISTANT_DB_PASSWORD`。开发脚本从本机文件读取配置；用 IDE 或 `java -jar` 启动时需自行注入环境变量。密钥不写入客户端或 Git。

### 启动 Android 联调

| 进程 | 配置与用途 |
| --- | --- |
| 8001 | 连接 MySQL。设置 `TRAVEL_ASSISTANT_AI_MODEL=openai`、`TRAVEL_ASSISTANT_AI_BASE_URL`、`TRAVEL_ASSISTANT_AI_API_KEY`、`TRAVEL_ASSISTANT_AI_CHAT_MODEL`，模型和网关均须支持流式工具调用、`role=tool` 续答和 `response_format=json_schema`。`TRAVEL_ASSISTANT_VISITOR_AI_ENABLED` 默认 `true`，设置 `false` 禁用联网智能问答。开关不等于已配置密钥。 |
| 8001 | `TRAVEL_ASSISTANT_AMAP_WEB_KEY` 是高德 Web 服务 Key。通过 [AgentScope 客户端](travel-assistant/travel-assistant-agent/src/main/java/com/yq/travel/agent/amap/AmapMcpClient.java) 访问[高德官方 MCP](https://lbs.amap.com/api/mcp-server/summary)，批量规划与静态底图仍用 Web API。`TRAVEL_ASSISTANT_MCP_URL` 只指向自建天气服务，默认 `http://127.0.0.1:8002/mcp`，不要改成高德或天气供应商地址。 |
| 8002 | 按[天气 MCP 配置说明](travel-assistant/travel-assistant-mcp-server/README.md)设置本机 `TRAVEL_ASSISTANT_QWEATHER_*` 五项：独立 API Host、开发者 ID、项目 ID、凭据 ID、Ed25519 私钥文件路径。仅此进程签发 JWT，不使用 API KEY 或高德 Key。未配置时天气不可用。 |
| 8000、8001 | 需要语义召回时，两端按下文配置一致的 Embedding 与 Qdrant 模型、维度、集合和访问权限。仅使用聊天模型和高德规划时不要求先导入攻略。 |

在仓库根目录分别打开 PowerShell 7 终端。以下游客 API 脚本使用 `mysql57` 配置；其他环境可用 IDEA 启动 [ApiApplication](travel-assistant/travel-assistant-api/src/main/java/com/yq/travel/api/ApiApplication.java)。

```powershell
# 终端 1：需要天气功能时先启动
pwsh -NoProfile -File ./travel-assistant/travel-assistant-mcp-server/run-dev.ps1

# 终端 2：启动游客 API
pwsh -NoProfile -File ./travel-assistant/travel-assistant-api/run-dev.ps1
```

用 Android Studio 单独打开 [Android 工程](travel-assistant/travel-assistant-android/README.md)，选择 JDK 17 和 Android SDK 35，运行 `app`。调试包默认通过 `http://10.0.2.2:8001/api/v1` 连接宿主机。新用户填写用户名、密码（8–128 位）和昵称，注册成功后自动登录。

<details>
<summary>联调示例、实网检查与旧版升级</summary>

**联调路径**：使用个人账号登录（`POST /api/v1/auth/login`），或注册并登录（`POST /api/v1/auth/register`），均使用 `application/json`。登录令牌有效期 30 天。登录后直接发送“明天两个人去泉州玩两天，想看古建筑”，核对 `POST /api/v1/chat/stream` 带 `aiConsent=true`，能收到 SSE 状态、正文和最终预览。确认该轮已提交到对话后，再手动保存行程。打开「行程安排」，确认有可用地图视野时客户端自动发起带 Bearer 认证的 `GET /api/v1/map/static`，核对高德底图、真实站点和可用路段；追问“明天当地天气如何”“第二天下午改看博物馆”，核对天气来源、实况观测时间或预报获取时间与改程确认前后的费用明细。

**天气来源和范围**：和风天气[实况](https://dev.qweather.com/docs/api/weather/weather-current/)与[每日预报](https://dev.qweather.com/docs/api/weather/weather-daily-forecast/)分开查询。预报覆盖北京时间今天至 9 天后，以实际返回的有效日期为准。问“长沙最近 7 天天气”从今天起一次查 7 天，“最近这几天”默认 3 天，直接返回逐日结果，不按天调用模型。查天气不改行程。规划时只查行程与预报窗口的交集；缺报不猜测晴雨、不据此改程，普通规划可继续。

**实网检查可能计费。** 先核对模型、地图和[天气服务配额](https://dev.qweather.com/docs/finance/pricing/)。可在 8002 启动后执行 `pwsh -NoProfile -File ./travel-assistant/travel-assistant-api/run-dev.ps1 -CheckLive`，使用 H2 内存库检查模型、地点、路段、天气和底图。脚本不会启动常驻 API。

**验证高德官方 MCP**：API 可出站访问 `mcp.amap.com` 后，可单独运行 `pwsh -NoProfile -File ./travel-assistant/travel-assistant-api/run-dev.ps1 -CheckAmapMcp`。仅使用公开地点和 H2 内存库，会消耗高德配额，不依赖模型、开发库或 8002。登录后可问“长沙市湖南省博物馆附近 1000 米有哪些湘菜馆？”或“长沙市湖南省博物馆到五一广场怎么坐公交？”。保存行程后到详情页点「导入高德地图」或单站「导航」，每次单独确认，需要设备已安装高德地图。

**失败处理**：模型未配置时，精确 FAQ 仍可直答，但不会生成模板行程。高德未返回可用地点时，需补充条件或重试。普通规划不强制依赖天气，按雨天条件调整行程则必须有有效预报。

若存储或向量库的大请求超时，可在游客 API 和管理后端的启动环境中设置 `TRAVEL_ASSISTANT_STORAGE_WRITE_SIZE=768`。默认 0 为普通传输。该设置仅作用于 [StorageHttp](travel-assistant/travel-assistant-biz/src/main/java/com/yq/travel/framework/storage/StorageHttp.java)，不改变聊天模型、MCP 客户端或系统网络。

**从旧版升级**：先停止旧服务，重新加载 Maven 工程并执行上面的 `clean verify`，避免旧 `McpController` 等编译产物残留。游客 JSON 和 SSE 消息已统一为 `Result<T>`，须同步重新构建 Android 客户端。

游客模式已取消。旧版匿名凭证不能继续访问，原匿名记录保留在服务端，不删除、不迁移到注册账号。已有个人账号即使缺少昵称或头像，仍可使用原用户名和密码登录。

</details>

### 启动管理后端

1. 新库按[首次启用管理账号](docs/database/README.md#首次启用管理账号)设置独立密码。脱敏脚本没有可直接登录的管理员。已有环境使用本环境的后台账号。
2. 准备项目专用的 Redis 和 MinIO 配置。启动会读取数据库并预热角色权限缓存，**不要与其他项目共用 Redis 逻辑库**。
3. 在运行环境中设置下表变量，凭据不要写入源码。默认使用 [dev](travel-assistant/travel-assistant-backend/src/main/resources/application-dev.yml)；[prod](travel-assistant/travel-assistant-backend/src/main/resources/application-prod.yml) 还需显式设置数据库 URL。

| 依赖 | 环境变量 |
| --- | --- |
| MySQL | `TRAVEL_ASSISTANT_DB_USERNAME`、`TRAVEL_ASSISTANT_DB_PASSWORD`；`TRAVEL_ASSISTANT_DB_URL` 在 dev 下默认连接 `127.0.0.1:3306/travel_assistant`。 |
| Redis | `TRAVEL_ASSISTANT_REDIS_HOST`，按需设置 `TRAVEL_ASSISTANT_REDIS_PORT`、`TRAVEL_ASSISTANT_REDIS_DATABASE`、`TRAVEL_ASSISTANT_REDIS_PASSWORD`。 |
| MinIO | `TRAVEL_ASSISTANT_MINIO_ACCESS_KEY`、`TRAVEL_ASSISTANT_MINIO_SECRET_KEY`；`TRAVEL_ASSISTANT_MINIO_ENDPOINT` 默认 `http://127.0.0.1:9000`。 |

```shell
java -jar travel-assistant/travel-assistant-backend/target/travel-assistant-backend-0.1.0-SNAPSHOT.jar --spring.profiles.active=dev
```

默认端口 `8000`，可通过 `TRAVEL_ASSISTANT_SERVER_PORT` 覆盖。启动后查看 [Swagger UI](http://localhost:8000/swagger-ui.html)。管理功能不依赖游客聊天模型。

### 启动 Web 管理端

使用 Node.js 20.19+（20.x）或 22.12+、pnpm。另开终端，从仓库根目录执行：

```shell
cd travel-assistant/travel-assistant-admin-web
pnpm install --frozen-lockfile --ignore-scripts
pnpm dev
```

默认访问 [http://localhost:3000](http://localhost:3000)。[开发配置](travel-assistant/travel-assistant-admin-web/.env.development) 默认关闭 Mock，将 `/dev-api` 请求去掉前缀后代理到 `http://localhost:8000`。后端端口变化时，同步调整 `VITE_APP_API_URL` 和 `VITE_APP_WS_ENDPOINT`。在前端目录执行 `pnpm run build` 可进行类型检查并生成 `dist/`。

<details>
<summary>可选：配置语义检索（Embedding 与 Qdrant）</summary>

### 远端 Embedding（可选）

开发和生产配置都支持独立的 OpenAI 兼容向量服务，默认关闭。按 [环境变量模板](travel-assistant/.env.example) 在 `travel-assistant/.env.local` 填写以下参数，无须启用聊天模型。

| 变量 | 填写方式 |
| --- | --- |
| `TRAVEL_ASSISTANT_AI_EMBEDDING_BASE_URL` | 服务商的基础地址。例如接口为 `https://gateway.example.com/v1/embeddings`，这里填 `https://gateway.example.com/v1`。 |
| `TRAVEL_ASSISTANT_AI_EMBEDDING_API_KEY` | 向量服务密钥本身，不加 `Bearer ` 前缀，勿提交到 Git。 |
| `TRAVEL_ASSISTANT_AI_EMBEDDING_MODEL` | 服务商提供的向量模型 ID，不是聊天模型名。 |
| `TRAVEL_ASSISTANT_AI_EMBEDDING_DIMENSIONS` | 可选，默认留空。仅在模型支持时填正整数。 |
| `TRAVEL_ASSISTANT_AI_EMBEDDING_PROVIDER` | 上述必填项填好后由 `none` 改为 `openai`，表示使用兼容协议。 |

IDEA 中在 `BackendApplication` 的环境变量配置中选中 `.env.local` 并重启；命令行启动时需先向进程注入这些变量。「Embedding 已配置」表示已装配模型，不代表远端调用成功。启用向量服务后，后台会把问法、攻略片段和检索测试问题发送给所配置的 Embedding 服务，请先确认资料可发送。

### Qdrant 向量库（可选）

在 `travel-assistant/.env.local` 的 Qdrant 区域填写下列参数，重启后端加载。开发和生产共用 [应用配置](travel-assistant/travel-assistant-backend/src/main/resources/application.yml)，不同环境应使用各自的地址或集合名。

| 变量 | 填写方式 |
| --- | --- |
| `TRAVEL_ASSISTANT_QDRANT_URL` | [REST 基础地址](https://qdrant.tech/documentation/quickstart/)，例如 `http://127.0.0.1:6333`。远端填服务商提供的 HTTPS 地址，不带 `/dashboard` 或 `/collections`。 |
| `TRAVEL_ASSISTANT_QDRANT_API_KEY` | [Qdrant 数据库密钥](https://qdrant.tech/documentation/cloud-quickstart/)，无鉴权时留空。不要使用 Embedding 密钥。 |
| `TRAVEL_ASSISTANT_QDRANT_FAQ_COLLECTION` | 问法集合，默认 `travel_faq`。 |
| `TRAVEL_ASSISTANT_QDRANT_DOCUMENT_COLLECTION` | 攻略片段集合，默认 `travel_document_chunk`。 |
| `TRAVEL_ASSISTANT_QDRANT_VECTOR_SIZE` | 两个集合的向量长度，须与实际模型输出一致。例如 `BAAI/bge-m3` 输出 1024 维时填 `1024`，不必额外发送 `dimensions` 参数。 |
| `TRAVEL_ASSISTANT_QDRANT_DISTANCE` | [集合距离度量](https://api.qdrant.tech/api-reference/collections/create-collection)，默认 `Cosine`。 |
| `TRAVEL_ASSISTANT_QDRANT_ENABLED` | 默认 `false`，填好后改为 `true`。 |

启用后，后台会检查集合并异步处理待建索引的 FAQ 和攻略；**缺失的集合及过滤索引由管理员在「检索测试」确认初始化**。已有集合的维度、距离度量或过滤字段类型不兼容时保留原集合并提示，不删库重建。FAQ 命中阈值由 `TRAVEL_ASSISTANT_FAQ_THRESHOLD` 控制，默认 `0.80`，变更距离度量后需重新评估。

</details>

## 首次使用旅游后台

1. 更新并重启后端，使用新版 Web 管理端。进入「系统管理 → 菜单管理 → 初始化旅游菜单」。完整目录共 35 项。旧版「攻略文档」合并到「知识库管理」，保留原按钮授权。到角色管理[核对页面和按钮权限](docs/后台菜单与权限.md)，重新登录。
2. 进入「旅游管理 → 检索测试 → 检查状态」。如需向量检索，先按上文配置 Embedding 和 Qdrant，核对环境与两个集合名后点击「初始化集合」。已就绪的集合不用重建。
3. 按需点击「导入旅游资料」。先确认目标库、MinIO 和市级区划。若已导入旧版一篇一库或三主题样例，先按[归类说明](docs/data/导入开发库.md#旧版开发资料归类)核对；普通导入只补缺，不移动已有攻略。后端以当前管理员身份逐条提交，已有记录跳过，不覆盖、不赋权。若中途出错，已成功的记录保留，处理问题后可再次导入。启动应用或初始化菜单**不会**导入这批资料。
4. 在「常见问答」展开问答，或在「知识库管理」左侧选择目录，在右侧「攻略文档 → 查看片段」点击「核对向量」。待索引就绪后回到「检索测试」试问「长沙简牍博物馆周一开门吗？」。服务尚未就绪时，新资料保留在待处理状态；已有失败记录需查明原因后从原行重建。

**知识库按城市和游客需求归类**。每个城市可按需建立景点攻略、美食攻略、住宿攻略、交通攻略、行程攻略、出行注意事项六类目录，同一类型只能建一个库。已有攻略分错类时，有[相应权限](docs/后台菜单与权限.md)的管理员可在文档行点击「调整归属」，选择同城其他已启用的目录。系统保留原件并异步重建索引，无须重新上传。

[长沙资料包](docs/data/changsha.json)含 12 条 FAQ、24 条相似问法、6 个知识库和 21 篇攻略，按上述顺序分别为 5、3、3、3、4、3 篇。加上 [10 条旅游风险提示词](docs/data/travel.json)，空库完整导入应新增 49 条主记录。详见[逐条来源及适用范围](docs/data/长沙资料说明.md)。这是资料包内容，不代表实库现状或目的地白名单；导入不会生成游客、会话或行程。未收录地区不能引用这批攻略作为当地依据。

## 开发文档

| 想了解 | 从这里开始 |
| --- | --- |
| 产品设计和业务规则 | [客户端方案](docs/prd/智能旅游助手客户端方案说明书.md) · [后台方案](docs/prd/智能旅游助手后台方案说明书.md)。方案包含设计目标，实际功能以当前代码为准。 |
| 服务端和数据模型 | [服务端编码规范](docs/服务端编码规范.md) · [数据库设计](docs/database/database-design.md) · [ER 图](docs/database/er-diagram.md) |
| 接口和排查 | [游客 API 与 SSE 契约](travel-assistant/travel-assistant-api/README.md#契约) · [天气 MCP](travel-assistant/travel-assistant-mcp-server/README.md) · [Android 联调与测试](travel-assistant/travel-assistant-android/README.md) |
| 运营配置 | [后台菜单与权限](docs/后台菜单与权限.md) · [资料导入](docs/data/导入开发库.md) · [长沙资料及来源](docs/data/长沙资料说明.md) |

## 上线前检查

- 收紧脚手架测试入口，调整新增后台用户的初始密码策略，复核运营角色和游客工具的权限边界。
- 生产环境使用 HTTPS，限制天气 MCP 的访问范围，关闭反向代理的 SSE 缓冲并预留处理长行程的时间。
- 回答预览只在单个 API 实例中暂存 5 分钟。部署多个实例前，需解决跨实例提交预览的问题。
- 使用独立测试账号核对模型的工具调用和结构化输出、地图和天气来源、服务配额及日志脱敏。

后端基于 `spring-cloud-alibaba-scaffold` 的 `scaffold-parent-v1` 迁移，保留[原工程许可](travel-assistant/LICENSE)。
