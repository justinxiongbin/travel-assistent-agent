# 旅游智能助手 · Android 客户端

对应[客户端方案说明书](../../docs/prd/智能旅游助手客户端方案说明书.md)。这是独立的 Kotlin / Jetpack Compose 工程。使用前必须登录，无有效登录态时直接显示登录表单，也可切换到注册表单。个人账号由独立的 Java / Spring Boot [travel-assistant-api](../travel-assistant-api/README.md) 服务认证，不使用管理端账号。客户端与服务端通过 JSON 契约交互，不共用源码。

## 运行

用 Android Studio 单独打开此目录，选择 JDK 17、Android SDK Platform 35 及 Build Tools 35.0.0。命令行构建时设置 `JAVA_HOME`，并在本目录的 `local.properties` 配置 `sdk.dir`，或通过 `ANDROID_HOME` 指定 SDK。首次构建需要下载 Gradle 和 Maven 依赖。

```powershell
.\gradlew.bat assembleDebug
.\gradlew.bat testDebugUnitTest lintDebug
```

调试版和发布版的包名均为 `com.yq.travel.android`。调试 APK 在 `app/build/outputs/apk/debug/app-debug.apk`，可安装到 Android 8.0（API 26）及以上设备，使用开发调试签名，不用于发布。发布时使用正式签名。高德服务由后端代理，APK 不含高德 SDK 或服务密钥。

界面测试使用 Robolectric（API 35），首次还会下载测试系统镜像依赖，截图在 `app/build/reports/screenshots/`。

## 接入游客 API

1. 按[项目说明](../../README.md)准备数据库，**仅在服务端**配置凭据。联调天气时，先为[天气 MCP](../travel-assistant-mcp-server/README.md)（8002）单独配置和风天气独立 API Host 与 Ed25519 JWT 凭据并启动。再为 `travel-assistant-api` 配置模型和高德 Web 服务凭据并启动。Android 只连接游客 API（默认 8001），不直连天气 MCP 或管理后台（8000）。
2. **Android Studio 模拟器**：调试包直接访问 `http://10.0.2.2:8001/api/v1`，不需要修改地址。已有账号输入用户名和密码登录。新用户点「没有账号，去注册」，填写用户名、密码（8–128 位）、昵称，点「注册并登录」。注册成功后自动登录，工作区加载完成后进入首页。注册资料不全时提示缺项，不发送请求。登录或注册失败时在表单内显示原因，不遮挡按钮，可直接重试或切换表单。
3. **USB 真机**：连接设备、开启 USB 调试并授权，在电脑上执行以下命令。重新连接 USB 后可能需要再次执行 `adb reverse`。如果已有本工程的不同签名安装包，请先保留资料，不要直接卸载。

```powershell
adb reverse tcp:8001 tcp:8001
.\gradlew.bat "-PTRAVEL_ASSISTANT_API_URL=http://127.0.0.1:8001/api/v1" installDebug
```

`TRAVEL_ASSISTANT_API_URL` 可通过同名 Gradle 属性或环境变量在构建时设置，需包含 `/api/v1`。调试包仅允许上述调试地址及 `localhost` 使用明文 HTTP；调试时请使用独立的测试密码。局域网或公网使用有效的 HTTPS 地址。发布包只接受 HTTPS 配置，缺少有效配置时不允许联网登录。修改配置后需重新构建。

**验证数据归属**：注册后到「我的」核对昵称、用户名和默认头像图标。发送“两个人去长沙玩三天，总预算 2000 元”，保存草稿，添加一条偏好。退出再登录，首页仍为空对话；历史记录、行程、偏好应分别可见。改用其他账号看不到这些内容。多设备同时操作出现版本冲突时，客户端重新拉取服务器记录，核对后再操作。

**验证天气**：分别问“大理现在天气如何？”“大理五天后的天气如何？”。有有效公报时，核对 `和风天气 · 实况` 或 `和风天气 · 预报` 及随附的[归因信息](https://dev.qweather.com/docs/terms/attribution/)，并检查目标日期。实况注明观测时间，预报注明本次公报首次获取时间，不能将获取时间写成发布时间。逐日预报按北京时间覆盖今天至 9 天后，具体以实际返回为准。再问“大理十天后的天气如何？”，应提示最早明天可查，不应显示正在查询当地天气。天气不可用时不应显示模型推测的晴雨。

**验证连续预报**：在长沙两日游、出发日期待定的对话中，问“最近这几天会下雪吗？”和“查一下最近 7 天的天气情况看看”。从北京时间今天起分别核对 3 天、7 天，不能只答其中一天或受行程天数限制。缺报要说明，不把降水概率当成降雪预报；查天气不能改动出发日或行程。

**可选：模拟器联调，不连接开发库**。在 IDEA 里从 API 测试类路径启动 [FixtureTestServer](../travel-assistant-api/src/test/java/com/yq/travel/api/FixtureTestServer.java)，然后在 Android 工程目录运行：

```powershell
.\gradlew.bat "-PTRAVEL_ASSISTANT_API_URL=http://10.0.2.2:18001/api/v1" installDebug
```

此服务使用 H2 内存库，进程退出后测试账号和行程丢失，不能验证真实资料检索或天气。恢复开发服务时重新安装默认地址的调试包。常规网络单元测试使用 MockWebServer，不需要启动上述服务。

也可以不打开模拟器，保持 `FixtureTestServer` 运行，在 Android 工程目录执行[真实接口契约测试](app/src/test/java/com/yq/travel/android/api/LocalH2ApiContractTest.kt)。它只连接 `127.0.0.1:18001`，通过 Java API、H2 和本地提供商替身验证注册登录、账号隔离、流式多轮规划、改程确认和历史恢复，不代表已测公网提供商；不设置开关时自动跳过。

```powershell
$env:TRAVEL_ASSISTANT_H2_CONTRACT = '1'
try {
    .\gradlew.bat :app:testDebugUnitTest --tests '*LocalH2ApiContractTest' --rerun
} finally {
    Remove-Item Env:TRAVEL_ASSISTANT_H2_CONTRACT
}
```

**数据与隐私**：登录令牌有效期 30 天。令牌过期、清除应用数据或更换设备后，可用原账号重新登录读取已提交的记录。旧版匿名凭证不再有效，原匿名记录保留在服务端，不删除、不迁移到个人账号。旧版本地档案不会自动读取、上传或与同名账号合并。升级前如有需要保留的设备资料，请先做好备份。服务端历史记录没有明细或坐标的，不推测其价格和路线。

## 界面与业务流程

- [界面组件](app/src/main/java/com/yq/travel/android/ui/Components.kt)集中定义颜色、20dp 页面边距、16dp 卡间距与 40ms 交错动效。页面内容使用 Compose，不在 WebView 中套网页。
- [文字排版](app/src/main/java/com/yq/travel/android/ui/Typography.kt)使用 Android 系统无衬线字族，中文按简体字形回退。正文 15sp，聊天输入和消息均为 16sp、行高 25sp，辅助说明为 13–14sp。正文里的数字随文字排版，只对金额、时间等单独显示的数据开启等宽数字。
- [助手回复](app/src/main/java/com/yq/travel/android/ui/MarkdownAnswer.kt)在流式生成、回答完成和重开历史时共用 Markdown 排版。使用 [commonmark-java](licenses/commonmark-java.txt) 解析，Compose 显示标题、粗体、斜体、列表、引用、代码、网页链接及可横向滚动的表格。用户提问和「查看提示」仍显示纯文本，复制按钮保留回答原文。不加载远程图片，也不执行 HTML。
- [首页对话](app/src/main/java/com/yq/travel/android/ui/Chat.kt)在登录或冷启动恢复登录后默认留空，不自动打开历史消息或关联上次行程。[海岸公路插画](app/src/main/res/drawable-nodpi/travel_coast.png)为生成素材，采用[顶部全景通铺](app/src/main/java/com/yq/travel/android/ui/Materials.kt)，在输入框上沿自然过渡到白底。标题和纸飞机分层排版，输入区支持长文本滚动。下方直接列出三个不重复的[随机问题](app/src/main/java/com/yq/travel/android/ui/Discovery.kt)，不另加卡片，点「换一换」换组，点问题只填入输入框。开始聊天后收起插画，输入框移到底部。切换底部标签保留当前对话和未发送的文字。
- 首页弹出键盘时，键盘覆盖快捷问题和底栏，不压缩封面或输入框。只有输入区会被挡住时才向上滚动；收起键盘后回到原位。聊天中的追问框仍随键盘上移。
- [最近对话](app/src/main/java/com/yq/travel/android/ui/History.kt)从左侧打开，可搜索、继续、删除或新建。点击右上角「＋」开启新对话；旧消息和已保存的行程保留。
- [我的](app/src/main/java/com/yq/travel/android/ui/Account.kt)顶部展示头像、昵称和用户名，下方是「个性化记忆」，出行偏好默认全部收起。偏好区可独立滚动，横向按钮固定在底部导航栏上方，独占一行。点「退出登录」并确认后返回登录页，可登录其他账号。历史会话从首页左上角进入，行程列表从底栏「我的行程」进入。
- [语音输入](app/src/main/java/com/yq/travel/android/ui/VoiceInput.kt)点击麦克风时才申请录音权限。中文底部面板显示计时、音量和设备返回的部分文字，不跳转到外部听写页。点「说完了」或系统检测到停顿后，最终文字插入光标处或替换选区，可修改后发送。取消或切到后台即停止，识别失败可重试或切回键盘。
- [语音服务](app/src/main/java/com/yq/travel/android/ui/SpeechSession.kt)通过 [SpeechRecognizer](https://developer.android.com/reference/android/speech/SpeechRecognizer) 使用手机已配置的中文识别服务。应用不保存音频文件，不向旅游后台发送录音。设备识别服务可能联网处理声音，手机没有可用服务时仍可打字。首次权限弹窗由系统提供，语言跟随系统。
- 登录后点发送、键盘发送、重试或重新生成，直接发起本轮联网请求，携带 `aiConsent=true`。首次提问不再弹窗，客户端不保存长期授权。点推荐问题或完成语音识别只填入文字。服务端可将问题、相关上下文和启用的偏好交给大模型，按需调用高德查询地点和路线，或由天气 MCP 调用和风天气查询目的地实况和预报。不要输入身份证号等敏感信息。个性化记忆开关只决定是否自动记录或使用偏好。
- [行程](app/src/main/java/com/yq/travel/android/ui/Trips.kt)直接由对话生成。目的地、人数、天数、可选出发日、总预算或人均预算可分次告知。保存后可改名、改期、设置起终点和住宿备注、继续对话或删除。行程调整须本人在有效期内确认后才生效。
- [路线详情](app/src/main/java/com/yq/travel/android/ui/TripDetail.kt)按服务端 `visits` 的日程、地址、时段、理由展示。费用按 `expenses` 的单价、数量和次数展示，区分已知、估算与待核价；未知不作为免费项目，也不计入小计。天气显示服务端指定的预报日期和结果，可点「查看提示」核对来源和预报获取时间。
- 打开「行程安排」时，[行程地图](app/src/main/java/com/yq/travel/android/ui/TripMap.kt)根据路线计算视野。视野有效时，客户端自动通过带登录令牌的 `GET /map/static` 请求[高德静态地图](https://lbs.amap.com/api/webservice/guide/api/staticmaps)，不读取设备定位。仅叠加服务端查询到的 GCJ-02 坐标与同日连续站点的真实路线，不在缺失处补直线。底图加载失败可点「重新加载」；没有地图时保留时间轴，可点已定位的地点[在高德打开](https://lbs.amap.com/api/uri-api/guide/mobile-web/point)。

- **导入与导航**：对本人已保存且站点信息完整的行程，详情页提供「导入高德地图」和逐站「导航」。导入和导航每次都需单独确认。客户端仅上传行程引用、版本和必要的站点序号，服务端从已保存行程读取地点。未安装高德时不请求链接；有坐标的站点可另行确认「打开地点」使用网页。详见 [MapActions](app/src/main/java/com/yq/travel/android/ui/MapActions.kt)。

## 网络与测试边界

- [注册](app/src/main/java/com/yq/travel/android/api/TravelApi.kt)调用 `POST /api/v1/auth/register`，使用 `application/json`，只提交 `username`、`password`、`nickname` 三个必填字段，不上传头像。登录只提交用户名和密码。旧账号已有的头像仍可显示，没有头像时使用默认图标。
- [Retrofit 客户端](app/src/main/java/com/yq/travel/android/api/TravelApi.kt)按后台统一的 `Result<T>` 解析普通 JSON 和 SSE 的每条 `data:`：只有 `code="00000"` 才读取 `data`，退出登录允许空数据。失败时读取 `msg`，并按 HTTP 401、409 等状态处理登录失效和版本冲突。静态地图成功时仍返回图片。
- `POST /chat/stream` 返回进度、分段文本和最终预览。只有收到成功的 `reply` 且预览 ID 有效才提交 `commit`，取消、断流或失败不提交。仅在流式接口明确返回 404/405 时回退到同样使用 `Result<T>` 的 `POST /chat/preview`，没有本地规划或报价兜底。实际地图、天气和模型能力取决于服务端配置及提供商覆盖范围。
- [工作区命令](app/src/main/java/com/yq/travel/android/api/Edit.kt)携带服务端版本，只有成功响应才更新当前记录。[登录令牌](app/src/main/java/com/yq/travel/android/api/TokenStore.kt)使用 Android Keystore 密钥加密、绑定服务地址、存于非备份目录。应用不保存密码，个人账号退出后清除本机登录态。
- [接口测试](app/src/test/java/com/yq/travel/android/ApiFlowTest.kt)和 [Compose 回归](app/src/test/java/com/yq/travel/android/TravelAppTest.kt)只连接测试进程内的 MockWebServer，不访问开发数据库或公网服务。上述 H2 联测须单独显式开启。
