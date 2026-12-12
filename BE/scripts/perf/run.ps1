<#
.SYNOPSIS
  Dựng stack petcare-perf, seed dữ liệu và chạy k6 theo ma trận cấu hình × mức tải × số lần (ADR-0166).

.EXAMPLE
  # Lô C1 (mặc định): dựng lại volume, seed, chạy 100 / 200 / 500 VU, mỗi mức 3 lần
  .\BE\scripts\perf\run.ps1 -Config C1 -Reset

.EXAMPLE
  # Đổi sang C2 (pool 30) trên cùng dữ liệu: BE được tạo lại với cấu hình mới
  .\BE\scripts\perf\run.ps1 -Config C2 -Vus 100,200,500 -Repeat 3 -Reset

.EXAMPLE
  # Thử nhanh: 1 VU, luồng S3, một lượt
  .\BE\scripts\perf\run.ps1 -Script single -S s3 -Vus 1 -Iterations 1

.EXAMPLE
  # S6: bật rate limit (BE tạo lại), 50 login trong 60 s
  .\BE\scripts\perf\run.ps1 -Script ratelimit

.EXAMPLE
  # Stress tìm điểm gãy (D22): 100 → 800 VU theo bậc, tự dừng khi p95 > 5 s hoặc lỗi > 5 %
  .\BE\scripts\perf\run.ps1 -Config C2 -Script stress

.EXAMPLE
  # Bảng trung vị của một lô (D23)
  python BE\scripts\perf\summarize.py "20261206-*_C1_mix_*"

.NOTES
  Chạy từ gốc repo, Docker Desktop đang chạy, có .env. Cần k6 trên Windows (choco install k6) hoặc -K6Docker (k6 chạy
  trong Docker, CÙNG VM với BE: chỉ để thử, không dùng cho số đo báo cáo, D6). Không chạy 23:00–24:00 giờ VN: luồng S3
  không còn khung giờ trong ngày (chi nhánh perf mở 00:00–23:59).
#>
param(
    [ValidateSet('C1', 'C2', 'C3')] [string] $Config = 'C1',
    # Chuỗi "100,200,500" chứ không phải [int[]]: qua `powershell -File`, [int[]] đọc "5,10" thành 510 (dấu phẩy nghìn).
    [string] $Vus = '100,200,500',
    [int] $Repeat = 3,
    # D21: interleaved = 100, 200, 500, 100, 200, 500, …; grouped = 100 × Repeat rồi 200 × Repeat …
    [ValidateSet('interleaved', 'grouped')] [string] $Order = 'interleaved',
    [ValidateSet('mix', 'single', 'contention', 'ratelimit', 'stress', 'rate')] [string] $Script = 'mix',
    [ValidateSet('s1', 's2', 's3')] [string] $S = 's1',
    [int] $Iterations = 0,
    [string] $Warmup = '1m',
    [string] $Ramp = '2m',
    [string] $Hold = '10m',
    [string] $Down = '1m',
    [int] $CoolDownSeconds = 60,
    [switch] $Reset,
    [switch] $JobsOff,
    [switch] $K6Docker,
    [switch] $NoBuild,
    # Bật pg_stat_statements (Postgres tạo lại container, volume giữ nguyên): mỗi lần chạy reset trước k6, xuất pgss.tsv sau k6
    [switch] $PgStat
)

$ErrorActionPreference = 'Stop'
$VuList = @($Vus -split '[,; ]+' | Where-Object { $_ } | ForEach-Object { [int]$_ })
$Root = (Resolve-Path (Join-Path $PSScriptRoot '..\..\..')).Path
$Perf = $PSScriptRoot
Set-Location $Root

if (-not (Test-Path (Join-Path $Root '.env'))) {
    throw 'Thiếu .env ở gốc repo: copy .env.example .env (docker compose cần JWT_SECRET).'
}

# ---------------------------------------------------------------- cấu hình đo (D4)
$Configs = @{
    C1 = @{ Pool = 10; Cpus = '2'; Mem = '1280m' }
    C2 = @{ Pool = 30; Cpus = '2'; Mem = '1280m' }
    C3 = @{ Pool = 30; Cpus = '4'; Mem = '2048m' }
}
$cfg = $Configs[$Config]
$env:PERF_POOL_SIZE = [string]$cfg.Pool
$env:BACKEND_CPUS = $cfg.Cpus
$env:BACKEND_MEM_LIMIT = $cfg.Mem
if ($Script -eq 'ratelimit') { $env:PERF_RATE_LIMIT_ENABLED = 'true' } else { $env:PERF_RATE_LIMIT_ENABLED = 'false' }
if ($PgStat) { $env:PERF_PG_PRELOAD = 'pg_stat_statements' } else { $env:PERF_PG_PRELOAD = '' }

# D2: tắt mọi job nền khi đo từng endpoint
$CronVars = @('PENDING_ACCOUNT_CLEANUP_CRON', 'NO_SHOW_CRON', 'APPOINTMENT_REMINDER_CRON', 'VACCINE_REMINDER_CRON',
    'FOLLOW_UP_REMINDER_CRON', 'VACCINE_OVERDUE_CRON', 'CASHIER_SHIFT_AUTO_CLOSE_CRON', 'PENDING_ORDER_DIGEST_CRON',
    'BOARDING_NO_SHOW_CRON', 'BOARDING_OVERDUE_CRON', 'STOCK_ALERT_DIGEST_CRON', 'NOTIFICATION_OUTBOX_CRON',
    'NOTIFICATION_OUTBOX_PRIORITY_CRON', 'NOTIFICATION_IN_APP_CRON', 'KNOWLEDGE_INDEX_CRON',
    'ONLINE_ORDER_PAYMENT_EXPIRY_CRON', 'ONLINE_ORDER_AUTO_CONFIRM_CRON', 'PAYMENT_TXN_EXPIRY_CRON')
foreach ($name in $CronVars) {
    if ($JobsOff) { Set-Item -Path "env:$name" -Value '-' } else { Remove-Item -Path "env:$name" -ErrorAction SilentlyContinue }
}

$Compose = @('compose', '-p', 'petcare-perf', '-f', (Join-Path $Root 'docker-compose.yml'),
    '-f', (Join-Path $Perf 'docker-compose.perf.yml'))
$Services = @('postgres', 'redis', 'mailpit', 'backend', 'prometheus', 'grafana')

function Invoke-Docker([string[]] $Arguments) {
    & docker @Arguments
    if ($LASTEXITCODE -ne 0) { throw "docker $($Arguments -join ' ') thất bại ($LASTEXITCODE)" }
}

function Wait-Ready {
    $deadline = (Get-Date).AddSeconds(300)
    while ((Get-Date) -lt $deadline) {
        try {
            $r = Invoke-RestMethod -Uri 'http://localhost:8083/readyz' -TimeoutSec 5
            if ($r.status -eq 'UP') { return }
        } catch { }
        Start-Sleep -Seconds 3
    }
    throw 'Backend không UP sau 300 s: docker logs petcare-perf-api'
}

# ---------------------------------------------------------------- stack + dữ liệu (D1, D15)
if ($Reset) {
    Write-Host '» Dọn stack petcare-perf (kể cả volume) …'
    Invoke-Docker ($Compose + @('down', '-v', '--remove-orphans'))
}
$up = $Compose + @('up', '-d')
if (-not $NoBuild) { $up += '--build' }
Write-Host "» Dựng stack petcare-perf, cấu hình $Config (pool $($cfg.Pool), BE $($cfg.Cpus) CPU / $($cfg.Mem)) …"
Invoke-Docker ($up + $Services)
Wait-Ready

$accounts = (& docker exec petcare-perf-postgres psql -U postgres -d petcare -At -c 'SELECT count(*) FROM accounts').Trim()
if ($accounts -eq '0') {
    & python (Join-Path $Perf 'seed_perf.py')
} else {
    & python (Join-Path $Perf 'seed_perf.py') --check
}
if ($LASTEXITCODE -ne 0) { throw 'seed_perf.py thất bại' }
if ($PgStat) {
    Invoke-Docker @('exec', 'petcare-perf-postgres', 'psql', '-U', 'postgres', '-d', 'petcare', '-q', '-c',
        'CREATE EXTENSION IF NOT EXISTS pg_stat_statements')
}

# ---------------------------------------------------------------- k6
$ScriptFile = @{ mix = 'mix.js'; single = 'single.js'; contention = 's5_contention.js'; ratelimit = 's6_rate_limit.js';
    stress = 'stress.js'; rate = 'rate.js' }[$Script]
$K6Dir = Join-Path $Perf 'k6'

if (-not $K6Docker -and -not (Get-Command k6 -ErrorAction SilentlyContinue)) {
    throw 'Không thấy k6: choco install k6 (hoặc winget install k6 --source winget), hoặc chạy với -K6Docker để thử.'
}

function Get-K6Version {
    if ($K6Docker) { return (& docker run --rm grafana/k6:latest version) -join ' ' }
    return (& k6 version) -join ' '
}

function Get-PowerSource {
    # E2: máy chạy pin hạ xung, số đo không so được với lúc cắm sạc
    $battery = Get-CimInstance Win32_Battery -ErrorAction SilentlyContinue | Select-Object -First 1
    $source = 'không có pin (máy bàn)'
    if ($battery) {
        if ($battery.BatteryStatus -eq 2) { $source = "cắm sạc (pin $($battery.EstimatedChargeRemaining) %)" }
        else { $source = "CHẠY PIN ($($battery.EstimatedChargeRemaining) %) - không dùng cho báo cáo" }
    }
    $scheme = (& powercfg /getactivescheme) -join ' '
    if ($scheme -match '\(([^)]*)\)') { $scheme = $Matches[1] }
    return "$source; power plan: $scheme"
}

function Write-EnvFile([string] $Dir, [int] $V, [int] $Run) {
    $cs = Get-CimInstance Win32_ComputerSystem
    $cpu = Get-CimInstance Win32_Processor | Select-Object -First 1
    $dockerInfo = (& docker info --format '{{.NCPU}} CPU, {{.MemTotal}} B') -join ' '
    @(
        "thoi_diem       = $((Get-Date).ToString('yyyy-MM-dd HH:mm:ss zzz'))",
        "commit          = $((& git rev-parse --short HEAD) -join '') (branch $((& git rev-parse --abbrev-ref HEAD) -join ''))",
        "git_status      = $(if ((& git status --porcelain) ) { 'có thay đổi chưa commit' } else { 'sạch' })",
        "kich_ban        = $Script $(if ($Script -eq 'single') { $S })",
        "cau_hinh        = $Config (Hikari $($cfg.Pool), BE $($cfg.Cpus) CPU / $($cfg.Mem))",
        "vus             = $V",
        "lan             = $Run / $Repeat",
        "warmup/ramp/hold/down = $Warmup / $Ramp / $Hold / $Down",
        "job_nen         = $(if ($JobsOff) { 'tắt' } else { 'mặc định' })",
        "rate_limit      = $($env:PERF_RATE_LIMIT_ENABLED)",
        "k6              = $(Get-K6Version) $(if ($K6Docker) { '(Docker, cùng VM với BE)' } else { '(Windows, ngoài VM)' })",
        "may             = $($cpu.Name), $($cpu.NumberOfLogicalProcessors) luồng, $([math]::Round($cs.TotalPhysicalMemory / 1GB, 1)) GB RAM",
        "docker_vm       = $dockerInfo",
        "nguon_dien      = $(Get-PowerSource)",
        "thu_tu          = $Order",
        "wslconfig       = $(if (Test-Path "$env:USERPROFILE\.wslconfig") { ((Get-Content "$env:USERPROFILE\.wslconfig") -join '; ') } else { 'không có' })"
    ) | Out-File -FilePath (Join-Path $Dir 'env.txt') -Encoding utf8
}

function Invoke-K6([string] $Dir, [int] $V, [string] $TestId) {
    # k6 ghi tiến độ ra stderr: với 'Stop', PowerShell 5.1 biến mỗi dòng stderr (2>&1) thành lỗi dừng script.
    $ErrorActionPreference = 'Continue'
    $envArgs = @('-e', "VUS=$V", '-e', "WARMUP=$Warmup", '-e', "RAMP=$Ramp", '-e', "HOLD=$Hold", '-e', "DOWN=$Down",
        '-e', "S=$S")
    $extra = @()
    if ($Iterations -gt 0) { $extra += @('--vus', "$V", '--iterations', "$Iterations") }
    $common = @('--tag', "testid=$TestId", '--out', 'experimental-prometheus-rw')
    if ($K6Docker) {
        $rel = "/perf/results/$(Split-Path $Dir -Leaf)"
        $dockerArgs = @('run', '--rm', '-i', '--network', 'petcare-perf-network',
            '-v', "${K6Dir}:/perf/k6:ro", '-v', "$(Join-Path $Perf 'results'):/perf/results",
            '-e', 'BASE_URL=http://backend:8080',
            '-e', 'K6_PROMETHEUS_RW_SERVER_URL=http://prometheus:9090/api/v1/write',
            '-e', 'K6_PROMETHEUS_RW_TREND_STATS=p(95),p(99),avg,max',
            '-e', 'K6_WEB_DASHBOARD=true', '-e', "K6_WEB_DASHBOARD_EXPORT=$rel/report.html",
            'grafana/k6:latest', 'run') + $envArgs + $extra + $common + @('--summary-export', "$rel/summary.json",
            "/perf/k6/$ScriptFile")
        & docker @dockerArgs 2>&1 | ForEach-Object { "$_" } | Tee-Object -Variable k6Lines | Out-Host
    } else {
        $env:BASE_URL = 'http://localhost:8083'
        $env:K6_PROMETHEUS_RW_SERVER_URL = 'http://localhost:9092/api/v1/write'
        $env:K6_PROMETHEUS_RW_TREND_STATS = 'p(95),p(99),avg,max'
        $env:K6_WEB_DASHBOARD = 'true'
        $env:K6_WEB_DASHBOARD_EXPORT = (Join-Path $Dir 'report.html')
        $k6Args = @('run') + $envArgs + $extra + $common + @('--summary-export', (Join-Path $Dir 'summary.json'),
            (Join-Path $K6Dir $ScriptFile))
        & k6 @k6Args 2>&1 | ForEach-Object { "$_" } | Tee-Object -Variable k6Lines | Out-Host
    }
    $exit = $LASTEXITCODE
    # Tee-Object -FilePath của PowerShell 5.1 ghi UTF-16: ghi log UTF-8 riêng
    $k6Lines | Out-File -FilePath (Join-Path $Dir 'k6.log') -Encoding utf8
    return $exit
}

# D23 / E9: CPU của Windows (máy chạy k6) lấy mẫu mỗi 5 s trong lúc chạy; WMI không phụ thuộc ngôn ngữ Windows.
function Start-HostCpuSampler([string] $File) {
    return Start-Job -ArgumentList $File -ScriptBlock {
        param($f)
        while ($true) {
            $v = (Get-CimInstance Win32_PerfFormattedData_PerfOS_Processor -Filter "Name='_Total'").PercentProcessorTime
            Add-Content -Path $f -Value $v
            Start-Sleep -Seconds 5
        }
    }
}

function Write-Window([string] $Dir, [double] $Start, [double] $End, [string] $CpuFile) {
    $samples = @()
    if (Test-Path $CpuFile) { $samples = @(Get-Content $CpuFile | Where-Object { $_ -match '^\d+$' } | ForEach-Object { [int]$_ }) }
    $avg = $null; $max = $null
    if ($samples.Count -gt 0) {
        $avg = [math]::Round(($samples | Measure-Object -Average).Average, 1)
        $max = ($samples | Measure-Object -Maximum).Maximum
    }
    $o = [ordered]@{ start = $Start; end = $End; host_cpu_avg = $avg; host_cpu_max = $max; host_cpu_samples = $samples.Count }
    ($o | ConvertTo-Json) | Out-File -FilePath (Join-Path $Dir 'window.json') -Encoding utf8
    if ($null -ne $avg -and $avg -gt 90) {
        Write-Host "  CẢNH BÁO: CPU máy chạy k6 trung bình $avg % > 90 %, lần chạy này có thể không hợp lệ (E9)" -ForegroundColor Yellow
    }
}

# Chẩn đoán cache (phương án D, 10/12/2026): CPU / RAM từng container mỗi 5 s (docker stats) và số liệu phía Redis.
function Start-ContainerSampler([string] $File) {
    return Start-Job -ArgumentList $File -ScriptBlock {
        param($f)
        Set-Content -Path $f -Value 'epoch,container,cpu_percent,mem_usage' -Encoding utf8
        while ($true) {
            $epoch = [DateTimeOffset]::UtcNow.ToUnixTimeSeconds()
            $lines = & docker stats --no-stream --format '{{.Name}},{{.CPUPerc}},{{.MemUsage}}' `
                petcare-perf-api petcare-perf-postgres petcare-perf-redis 2>$null
            foreach ($l in $lines) { Add-Content -Path $f -Value "$epoch,$($l -replace '%', '')" -Encoding utf8 }
            Start-Sleep -Seconds 3
        }
    }
}

function Invoke-RedisCli([string[]] $Arguments) {
    $ErrorActionPreference = 'Continue'
    return (& docker exec petcare-perf-redis redis-cli @Arguments 2>&1 | ForEach-Object { "$_" })
}

# Trước k6: xóa thống kê lệnh, slowlog (ngưỡng mặc định 10 ms) và bật latency monitor 25 ms
function Reset-RedisStats([string] $Dir) {
    Invoke-RedisCli @('CONFIG', 'RESETSTAT') | Out-Null
    Invoke-RedisCli @('SLOWLOG', 'RESET') | Out-Null
    Invoke-RedisCli @('CONFIG', 'SET', 'latency-monitor-threshold', '25') | Out-Null
    Invoke-RedisCli @('LATENCY', 'RESET') | Out-Null
    (@('# INFO cpu trước k6') + (Invoke-RedisCli @('INFO', 'cpu'))) | Out-File -FilePath (Join-Path $Dir 'redis-before.txt') -Encoding utf8
}

# Sau k6: thống kê lệnh (thời gian thực thi phía server), CPU, client, bộ nhớ, latency, slowlog
function Save-RedisStats([string] $Dir) {
    $out = @()
    foreach ($section in @('commandstats', 'latencystats', 'stats', 'cpu', 'clients', 'memory')) {
        $out += "# INFO $section"
        $out += Invoke-RedisCli @('INFO', $section)
    }
    $out += '# LATENCY LATEST (sự kiện > 25 ms: tên, lúc cuối, ms lần cuối, ms lớn nhất)'
    $out += Invoke-RedisCli @('LATENCY', 'LATEST')
    $out += '# SLOWLOG LEN / GET 20 (lệnh > 10 ms thời gian thực thi)'
    $out += Invoke-RedisCli @('SLOWLOG', 'LEN')
    $out += Invoke-RedisCli @('SLOWLOG', 'GET', '20')
    $out | Out-File -FilePath (Join-Path $Dir 'redis.txt') -Encoding utf8
}

function Invoke-Psql([string] $Sql) {
    $ErrorActionPreference = 'Continue'
    return (& docker exec petcare-perf-postgres psql -U postgres -d petcare -At -F "`t" -c $Sql 2>&1 | ForEach-Object { "$_" })
}

# -PgStat: số lần chạy và thời gian thực thi của từng câu (chỉ câu client gửi, pg_stat_statements.track = top)
function Reset-PgStat { if ($PgStat) { Invoke-Psql 'SELECT pg_stat_statements_reset()' | Out-Null } }
function Save-PgStat([string] $Dir) {
    if (-not $PgStat) { return }
    $rows = Invoke-Psql ("SELECT calls, round(total_exec_time::numeric, 3), rows, regexp_replace(query, '\s+', ' ', 'g') " +
        "FROM pg_stat_statements s JOIN pg_database d ON d.oid = s.dbid WHERE d.datname = 'petcare' ORDER BY calls DESC")
    (@("calls`ttotal_exec_ms`trows`tquery") + $rows) | Out-File -FilePath (Join-Path $Dir 'pgss.tsv') -Encoding utf8
}

function Get-EpochNow { return [double]([DateTimeOffset]::UtcNow.ToUnixTimeMilliseconds()) / 1000 }

$ResultsRoot = Join-Path $Perf 'results'
New-Item -ItemType Directory -Force -Path $ResultsRoot | Out-Null
$batch = (Get-Date).ToString('yyyyMMdd-HHmm')
$failed = @()

if ($Script -eq 'ratelimit') { $VuList = @(50); $Repeat = 1 }
if ($Script -eq 'stress') { $VuList = @(800); $Repeat = 1 }

# D21: danh sách lần chạy theo thứ tự
$plan = @()
if ($Order -eq 'interleaved') {
    for ($r = 1; $r -le $Repeat; $r++) { foreach ($v in $VuList) { $plan += , @($v, $r) } }
} else {
    foreach ($v in $VuList) { for ($r = 1; $r -le $Repeat; $r++) { $plan += , @($v, $r) } }
}
Write-Host "» Thứ tự ($Order): $(($plan | ForEach-Object { "$($_[0])VU#$($_[1])" }) -join ' → ')"

$runs = 0
foreach ($item in $plan) {
    $v = $item[0]; $r = $item[1]
    if ($true) {
        if ($runs -gt 0 -and $CoolDownSeconds -gt 0) {
            Write-Host "» Nghỉ $CoolDownSeconds s giữa hai lần chạy …"
            Start-Sleep -Seconds $CoolDownSeconds
        }
        $runs++
        $unit = if ($Script -eq 'rate') { 'rps' } else { 'vu' }
        $name = "${batch}_${Config}_${Script}$(if ($Script -eq 'single') { "-$S" })_${v}${unit}_r$r"
        $dir = Join-Path $ResultsRoot $name
        New-Item -ItemType Directory -Force -Path $dir | Out-Null
        Write-EnvFile $dir $v $r
        Write-Host "» k6 $ScriptFile — $v VU, lần $r / $Repeat → $dir"
        $cpuFile = Join-Path $dir 'host-cpu.txt'
        $sampler = Start-HostCpuSampler $cpuFile
        $containerSampler = Start-ContainerSampler (Join-Path $dir 'containers.csv')
        Reset-RedisStats $dir
        Reset-PgStat
        $t0 = Get-EpochNow
        $code = Invoke-K6 $dir $v $name
        $t1 = Get-EpochNow
        Save-RedisStats $dir
        Save-PgStat $dir
        Stop-Job $sampler; Remove-Job $sampler -Force
        Stop-Job $containerSampler; Remove-Job $containerSampler -Force
        Write-Window $dir $t0 $t1 $cpuFile
        if ($Script -eq 'stress' -and $code -eq 99) {
            Write-Host "  Stress dừng ở ngưỡng (k6 exit 99) - đúng thiết kế; điểm gãy: số VU lúc dừng (summarize.py, Grafana)"
        } elseif ($code -ne 0) { $failed += "$name (k6 exit $code)" }
        if ($Script -ne 'ratelimit') {
            # Prometheus cần vài giây để nhận lô remote-write cuối của k6
            Start-Sleep -Seconds 10
            & python (Join-Path $Perf 'collect_metrics.py') $dir
            if ($LASTEXITCODE -ne 0) { Write-Host "  collect_metrics.py lỗi cho $name" -ForegroundColor Yellow }
        }
    }
}

Write-Host ''
Write-Host "Grafana: http://localhost:3002 (dashboard 'Pet Care · Đo tải k6', biến 'Lần chạy' = tên thư mục)"
if ($failed.Count -gt 0) {
    Write-Host 'Lần chạy trượt threshold hoặc lỗi:' -ForegroundColor Yellow
    $failed | ForEach-Object { Write-Host "  - $_" -ForegroundColor Yellow }
    exit 1
}
Write-Host 'Mọi lần chạy đạt threshold.' -ForegroundColor Green
