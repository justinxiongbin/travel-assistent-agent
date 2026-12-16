#requires -Version 7
[CmdletBinding()]
param([switch]$SkipBuild)
$ErrorActionPreference = 'Stop'
$project = Split-Path -Parent $PSScriptRoot
if (!$env:JAVA_HOME) { throw 'Set JAVA_HOME to JDK 17.' }
$java = Join-Path $env:JAVA_HOME 'bin/java.exe'
if (!(Test-Path -LiteralPath $java)) { throw 'Set JAVA_HOME to JDK 17.' }
if (!$SkipBuild) {
    # 独立服务不依赖 biz；只清理本模块，防止旧协议 Controller 混进新 JAR。
    & mvn -f (Join-Path $project 'pom.xml') -pl travel-assistant-mcp-server clean package -DskipTests
    if ($LASTEXITCODE -ne 0) { throw 'Build failed.' }
}
$jar = Join-Path $PSScriptRoot 'target/travel-assistant-mcp-server-0.1.0-SNAPSHOT.jar'
if (!(Test-Path -LiteralPath $jar)) { throw 'Build the MCP server first.' }
$cfg = Join-Path $project '.env.local'
$start = [Diagnostics.ProcessStartInfo]::new()
$start.UseShellExecute = $false
$start.FileName = $java
$start.WorkingDirectory = $PSScriptRoot
$start.ArgumentList.Add('-Dfile.encoding=UTF-8')
$start.ArgumentList.Add('-Duser.timezone=Asia/Shanghai')
$start.ArgumentList.Add('-jar')
$start.ArgumentList.Add($jar)
$weatherKeys = @('HOST', 'DEVELOPER_ID', 'PROJECT_ID', 'KEY_ID', 'PRIVATE_KEY_PATH') |
    ForEach-Object { "TRAVEL_ASSISTANT_QWEATHER_$_" }
$allowed = $weatherKeys + @('TRAVEL_ASSISTANT_MCP_ADDRESS', 'TRAVEL_ASSISTANT_MCP_PORT')
foreach ($key in @($start.Environment.Keys)) {
    if ($key -like 'TRAVEL_ASSISTANT_*' -and $key -notin $allowed) {
        [void]$start.Environment.Remove($key)
    }
}
if (Test-Path -LiteralPath $cfg) {
    foreach ($line in (Get-Content -LiteralPath $cfg -Encoding UTF8)) {
        if ($line -match '^\s*([A-Z0-9_]+)=(.*)$') {
            $key=$Matches[1]
            $value=$Matches[2].Trim()
            if ($key -notin $allowed) { continue }
            if ($value -match '^"(.*)"$' -or $value -match "^'(.*)'$") { $value=$Matches[1] }
            if (!$start.Environment.ContainsKey($key)) { $start.Environment[$key]=$value }
        }
    }
}
$missing = @($weatherKeys | Where-Object { [string]::IsNullOrWhiteSpace($start.Environment[$_]) })
if ($missing.Count) {
    Write-Warning "和风天气 JWT 配置缺少 $($missing -join '、')，天气工具将返回不可用。"
}
# 不占用已有进程，端口冲突交由 Spring 报错，不结束其他进程。
$process=[Diagnostics.Process]::Start($start)
try { $process.WaitForExit(); exit $process.ExitCode }
finally { $process.Dispose() }
