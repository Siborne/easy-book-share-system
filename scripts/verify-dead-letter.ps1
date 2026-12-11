<#
.SYNOPSIS
    死信链路联调：消费异常后消息进入死信队列并保留，供排查与重放。
.DESCRIPTION
    覆盖 T-906。需要应用、RabbitMQ、MySQL 已由 compose 启动。
    通过向 book.events 投递一条非法 JSON 的 book.view 消息触发反序列化异常，
    结束后清理死信队列与临时文件。
    告警日志默认每 5 分钟才打印一次，脚本会临时把监控间隔调到 10 秒，
    验证后恢复原值并重建 app 容器。
.PARAMETER BaseUrl
    应用地址，默认 http://localhost:8080。
.PARAMETER SkipMonitorRestart
    跳过监控间隔调整，直接检查最近 6 分钟日志（需监控任务已在本轮运行过）。
.EXAMPLE
    pwsh -File scripts\verify-dead-letter.ps1
#>
param(
    [string]$BaseUrl = 'http://localhost:8080',
    [switch]$SkipMonitorRestart
)

$ErrorActionPreference = 'Stop'
$work = Join-Path $env:TEMP ("book-share-dead-" + (Get-Date -Format 'HHmmss'))
New-Item -ItemType Directory -Force -Path $work | Out-Null
$script:failures = 0

function Assert-That {
    param([string]$Name, [bool]$Condition, [string]$Detail = '')
    if ($Condition) {
        Write-Output "PASS  $Name"
    } else {
        $script:failures++
        Write-Output "FAIL  $Name  $Detail"
    }
}

function Get-QueueDepth {
    param([string]$Queue)
    $lines = (docker exec bookshare-rabbitmq rabbitmqctl -q list_queues name messages 2>$null |
        Out-String) -split "`r?`n"
    foreach ($line in $lines) {
        $cols = ($line -split '\s+') | Where-Object { $_ -ne '' }
        if ($cols.Count -ge 2 -and $cols[0] -eq $Queue) {
            return [int]$cols[1]
        }
    }
    return -1
}

function Restart-App {
    param([string]$ComposeFile)
    # docker compose 把进度写到 stderr；Stop 模式下会被当成终止错误，这里局部放宽。
    $previous = $ErrorActionPreference
    $ErrorActionPreference = 'Continue'
    try {
        docker compose -p book-share -f $ComposeFile up -d app 2>&1 | Out-Null
    } finally {
        $ErrorActionPreference = $previous
    }
}

$deadBefore = Get-QueueDepth 'book.dead.queue'
Assert-That "死信队列可读取 (depth=$deadBefore)" ($deadBefore -ge 0)

# 用非法 JSON 触发消费端反序列化失败，确保消息进入死信而不是被业务逻辑忽略
$pair = [Convert]::ToBase64String([Text.Encoding]::ASCII.GetBytes('guest:guest'))
$headers = @{ Authorization = "Basic $pair" }
$publish = @{
    properties       = @{ content_type = 'application/json' }
    routing_key      = 'book.view'
    payload          = '{not-json'
    payload_encoding = 'string'
} | ConvertTo-Json -Depth 4
Invoke-RestMethod -Method Post -Uri 'http://localhost:15672/api/exchanges/%2F/book.events/publish' `
    -Headers $headers -ContentType 'application/json' -Body $publish | Out-Null

$grew = $false
for ($i = 0; $i -lt 15; $i++) {
    Start-Sleep -Seconds 2
    if ((Get-QueueDepth 'book.dead.queue') -gt $deadBefore) {
        $grew = $true
        break
    }
}
$deadAfter = Get-QueueDepth 'book.dead.queue'
Assert-That "消费异常后进入死信 (before=$deadBefore after=$deadAfter)" $grew
Assert-That "死信消息被保留而非 ACK (depth=$deadAfter)" ($deadAfter -gt $deadBefore)

$logHit = $false
if (-not $SkipMonitorRestart) {
    $composeFile = Join-Path $PSScriptRoot '..\docker\docker-compose.yml'
    $previous = $env:BOOK_DEAD_MONITOR_INTERVAL_MS
    $previousInitial = $env:BOOK_DEAD_MONITOR_INITIAL_DELAY_MS
    try {
        $env:BOOK_DEAD_MONITOR_INTERVAL_MS = '10000'
        $env:BOOK_DEAD_MONITOR_INITIAL_DELAY_MS = '5000'
        Restart-App $composeFile
        # 等容器重启完成：端口未就绪时日志里还没有本轮启动记录。
        $curl = Join-Path $env:SystemRoot 'System32\curl.exe'
        for ($i = 0; $i -lt 24; $i++) {
            Start-Sleep -Seconds 5
            $code = & $curl --noproxy '*' -s -o NUL -w '%{http_code}' "$BaseUrl/"
            if ($code -eq '200') {
                break
            }
        }
        for ($i = 0; $i -lt 30; $i++) {
            Start-Sleep -Seconds 5
            $probe = (docker logs bookshare-app --since 3m 2>&1 | Out-String)
            if ($probe -match '死信队列存在待处理消息') {
                $logHit = $true
                break
            }
        }
    } finally {
        $env:BOOK_DEAD_MONITOR_INTERVAL_MS = $previous
        $env:BOOK_DEAD_MONITOR_INITIAL_DELAY_MS = $previousInitial
        Restart-App $composeFile
    }
} else {
    $logHit = (docker logs bookshare-app --since 6m 2>&1 | Out-String) -match '死信队列存在待处理消息'
}

Assert-That '监控任务记录死信告警日志' ([bool]$logHit)

docker exec bookshare-rabbitmq rabbitmqctl purge_queue book.dead.queue 2>$null | Out-Null
$deadCleaned = Get-QueueDepth 'book.dead.queue'
Assert-That "清理后死信队列归零 (depth=$deadCleaned)" ($deadCleaned -eq 0)

Write-Output ''
if ($script:failures -eq 0) {
    Write-Output 'ALL PASSED'
} else {
    Write-Output "FAILED: $($script:failures) 项"
    exit 1
}
