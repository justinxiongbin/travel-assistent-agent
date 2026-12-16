#requires -Version 7.0
[CmdletBinding()]
param(
    [ValidateSet('check','apply-dev','retry-dev','regroup-dev','verify')]
    [string]$Mode = 'check',
    [switch]$SkipBuild
)
$ErrorActionPreference = 'Stop'
$project = (Resolve-Path -LiteralPath (Join-Path $PSScriptRoot '../../travel-assistant')).Path
$java = Join-Path $env:JAVA_HOME 'bin/java'
$target = Join-Path $project 'travel-assistant-backend/target'
if (-not $SkipBuild) {
    & mvn -f (Join-Path $project 'pom.xml') -Pmysql57 -pl travel-assistant-backend -am package -DskipTests -q
    if ($LASTEXITCODE) { throw 'Backend build failed' }
}
$jar = @(Get-ChildItem -LiteralPath $target -File -Filter 'travel-assistant-backend-*.jar')
if ($jar.Count -ne 1) { throw 'Expected a single Spring Boot backend JAR' }
$classes = Join-Path $target 'test-classes'
$start = [System.Diagnostics.ProcessStartInfo]::new()
$start.FileName = $java
$start.WorkingDirectory = $project
$start.UseShellExecute = $false
$start.CreateNoWindow = $true

# 仅把项目 .env.local 的目标配置传给这一进程。不执行配置文本，也不写用户或系统环境。
foreach ($k in @($start.Environment.Keys)) {
    if ($k -like 'TRAVEL_ASSISTANT_*' -and $k -ne 'TRAVEL_ASSISTANT_STORAGE_WRITE_SIZE') {
        [void]$start.Environment.Remove($k)
    }
}
foreach ($line in Get-Content -LiteralPath (Join-Path $project '.env.local') -Encoding utf8) {
    if ($line -match '^\s*(TRAVEL_ASSISTANT_(?:DB|MINIO|QDRANT|AI_EMBEDDING|STORAGE_WRITE)_[A-Z_]+)=(.*)$') {
        $key = $Matches[1]
        $value = $Matches[2].Trim()
        if ($value -match '^"(.*)"$' -or $value -match "^'(.*)'$") { $value = $Matches[1] }
        $start.Environment[$key] = $value
    }
}
foreach ($argument in @(
    '-Dfile.encoding=UTF-8',
    "-Dloader.path=$classes",
    '-Dloader.main=com.yq.travel.backend.service.travel.impl.TravelSeedCommand',
    '-cp', $jar[0].FullName,
    'org.springframework.boot.loader.launch.PropertiesLauncher', "--$Mode"
)) { $start.ArgumentList.Add($argument) }
$process = [System.Diagnostics.Process]::Start($start)
try {
    $process.WaitForExit()
    if ($process.ExitCode) { throw "Travel seed command failed (exit $($process.ExitCode))" }
} finally { $process.Dispose() }
