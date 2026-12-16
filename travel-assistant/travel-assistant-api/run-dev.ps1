#requires -Version 7
[CmdletBinding()]
param([switch]$SkipBuild, [switch]$CheckLive, [switch]$CheckAmapMcp)
$ErrorActionPreference = 'Stop'
if ($CheckLive -and $CheckAmapMcp) { throw 'Select only one live check.' }
$isCheck = $CheckLive -or $CheckAmapMcp
$project = Split-Path -Parent $PSScriptRoot

# 仅清理游客服务与 Agent，避免已删除的类被重新打包，也不清理运行中后台共享的 biz 目录。
function Build-VisitorApi {
    $pom = Join-Path $project 'pom.xml'
    & mvn -f $pom -Pmysql57 -pl 'travel-assistant-agent,travel-assistant-api' clean
    if ($LASTEXITCODE -ne 0) { throw 'Clean failed.' }

    $goals = @('package', '-DskipTests')
    if ($isCheck) {
        $goals += @('dependency:build-classpath', '-Dmdep.outputFile=target/test-classpath.txt')
    }
    & mvn -f $pom -Pmysql57 -pl travel-assistant-api -am @goals
    if ($LASTEXITCODE -ne 0) { throw 'Build failed.' }
}

$java = Join-Path $env:JAVA_HOME 'bin/java.exe'
if (!(Test-Path -LiteralPath $java)) { throw 'Set JAVA_HOME to JDK 17.' }
$cfg = Join-Path $project '.env.local'
$start = [Diagnostics.ProcessStartInfo]::new()
$start.UseShellExecute = $false
$start.FileName = $java
$start.WorkingDirectory = $PSScriptRoot
$start.ArgumentList.Add('-Dfile.encoding=UTF-8')
$start.ArgumentList.Add('-Duser.timezone=Asia/Shanghai')
# 和风天气配置只交给独立的天气 MCP，游客 API 只保留地图所用的高德 Web 服务 Key。
foreach ($key in @($start.Environment.Keys)) {
    if ($key -like 'TRAVEL_ASSISTANT_QWEATHER_*' -or
        ($key -like 'TRAVEL_ASSISTANT_AMAP_*' -and $key -ne 'TRAVEL_ASSISTANT_AMAP_WEB_KEY')) {
        [void]$start.Environment.Remove($key)
    }
}
if (Test-Path -LiteralPath $cfg) {
    foreach ($line in (Get-Content -LiteralPath $cfg -Encoding UTF8)) {
        if ($line -match '^\s*(TRAVEL_ASSISTANT_(?:AMAP_WEB_KEY|(?:DB_|API_|AI_|QDRANT_|MCP_|VISITOR_|DOCUMENT_|FAQ_|STORAGE_)[A-Z0-9_]+))=(.*)$') {
            $key=$Matches[1]
            $value=$Matches[2].Trim()
            if ($value -match '^"(.*)"$' -or $value -match "^'(.*)'$") { $value=$Matches[1] }
            if (!$start.Environment.ContainsKey($key)) { $start.Environment[$key]=$value }
        }
    }
}
if ($isCheck) {
    # 官方 MCP 自检只需要 Web 服务 Key，不向自检进程传递模型、数据库或本地天气配置。
    $required = @('TRAVEL_ASSISTANT_AMAP_WEB_KEY')
    $allowed = $required
    if ($CheckLive) {
        $required += @('TRAVEL_ASSISTANT_AI_MODEL','TRAVEL_ASSISTANT_AI_BASE_URL','TRAVEL_ASSISTANT_AI_API_KEY',
                       'TRAVEL_ASSISTANT_AI_CHAT_MODEL')
        $allowed = $required + @('TRAVEL_ASSISTANT_MCP_URL','TRAVEL_ASSISTANT_VISITOR_AI_ENABLED')
    }
    foreach ($key in @($start.Environment.Keys)) {
        if ($key -like 'TRAVEL_ASSISTANT_*' -and $key -notin $allowed) { [void]$start.Environment.Remove($key) }
    }
    $missing = @($required | Where-Object { [string]::IsNullOrWhiteSpace($start.Environment[$_]) })
    if ($CheckLive -and $start.Environment['TRAVEL_ASSISTANT_AI_MODEL'] -ne 'openai') { $missing += 'TRAVEL_ASSISTANT_AI_MODEL=openai' }
    if ($CheckLive -and $start.Environment['TRAVEL_ASSISTANT_VISITOR_AI_ENABLED'] -eq 'false') { $missing += 'TRAVEL_ASSISTANT_VISITOR_AI_ENABLED=true' }
    if ($missing.Count) { throw "请配置 $($missing -join ', ')" }
    if (!$SkipBuild) { Build-VisitorApi }
    $classpath = (Get-Content -Raw -LiteralPath (Join-Path $PSScriptRoot 'target/test-classpath.txt')).Trim()
    $start.ArgumentList.Add('-cp')
    # Maven 已包含 biz 和 agent；打包后再加入其 classes 会导致 MyBatis 重复加载同一映射。
    $start.ArgumentList.Add((@('target/test-classes','target/classes',$classpath) -join [IO.Path]::PathSeparator))
    $main = if ($CheckAmapMcp) { 'com.yq.travel.api.LiveAmapMcpCheck' } else { 'com.yq.travel.api.LiveTravelCheck' }
    $start.ArgumentList.Add($main)
    $start.ArgumentList.Add('--public-places')
} else {
    foreach ($key in 'TRAVEL_ASSISTANT_DB_URL','TRAVEL_ASSISTANT_DB_USERNAME','TRAVEL_ASSISTANT_DB_PASSWORD') {
        if (!$start.Environment[$key]) { throw "Missing $key" }
    }
    if (!$SkipBuild) { Build-VisitorApi }
    $jar = Join-Path $PSScriptRoot 'target/travel-assistant-api-0.1.0-SNAPSHOT.jar'
    if (!(Test-Path -LiteralPath $jar)) { throw 'Build the API first.' }
    $start.ArgumentList.Add('-jar')
    $start.ArgumentList.Add($jar)
}
# 不占用已有进程，端口冲突交由 Spring 报错，不结束其他进程。
$process=[Diagnostics.Process]::Start($start)
try { $process.WaitForExit(); exit $process.ExitCode }
finally { $process.Dispose() }
