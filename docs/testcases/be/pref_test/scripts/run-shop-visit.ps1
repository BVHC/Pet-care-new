<#
.SYNOPSIS
  Đo riêng hai module visit và shop để kiểm giả thuyết chậm. Giống run-module.ps1 (C2, 500 VU, 1m/2m/15m/1m, seed lại trước
  mỗi lần), thêm: mẫu pg_stat_activity mỗi 2 giây (pg-activity.tsv), pg_stat_statements (pgss.tsv), diễn biến theo phút
  (timeline.txt).

.EXAMPLE
  powershell -File docs\testcases\be\pref_test\scripts\run-shop-visit.ps1
  powershell -File docs\testcases\be\pref_test\scripts\run-shop-visit.ps1 -Cases shop

.NOTES
  XÓA volume của project `petcare-perf` trước mỗi lần đo. Không đụng stack dev.
  visit-khong-ngay = visit nhưng GET /visits?date= được thay bằng danh sách chưa xong (tổng số request không đổi).
  visit-phan-trang = visit nhưng GET /visits?date= gửi thêm page=0&size=20 (ADR-0180).
#>
param(
    # Danh sách cách nhau bằng dấu phẩy: visit, visit-khong-ngay, visit-phan-trang, shop
    [string] $Cases = 'visit,visit-khong-ngay,shop',
    [int] $Vus = 500,
    [string] $Warmup = '1m', [string] $Ramp = '2m', [string] $Hold = '15m', [string] $Down = '1m',
    [string] $Suffix = '',
    # Trần CPU container backend. Khác 2.5 là cấu hình khác C2: đặt kèm -Suffix để không lẫn với số liệu cũ
    [string] $BeCpus = '2.5',
    [switch] $NoBuild,
    # Bỏ kiểm tra khung giờ 08:00-22:30; không để lần chạy qua nửa đêm
    [switch] $AnyTime
)
$ErrorActionPreference = 'Stop'
$Here = $PSScriptRoot
$Root = (Resolve-Path (Join-Path $Here '..\..\..\..\..')).Path
$Perf = Join-Path $Root 'BE\scripts\perf'
$ResultsRoot = Join-Path (Split-Path $Here -Parent) 'results'
$Pg = 'petcare-perf-postgres'
Set-Location $Root
$CaseList = @($Cases -split ',' | ForEach-Object { $_.Trim() } | Where-Object { $_ })
$CaseList | ForEach-Object { if ($_ -notin @('visit', 'visit-khong-ngay', 'visit-phan-trang', 'shop')) { throw "Không có trường hợp $_" } }

$env:PERF_POOL_SIZE = '30'; $env:PERF_BACKEND_CPUS = $BeCpus; $env:BACKEND_CPUS = $BeCpus; $env:BACKEND_MEM_LIMIT = '1280m'
$env:PERF_RATE_LIMIT_ENABLED = 'false'; $env:PERF_PG_PRELOAD = 'pg_stat_statements'
$env:BASE_URL = 'http://localhost:8083'
$env:K6_PROMETHEUS_RW_SERVER_URL = 'http://localhost:9092/api/v1/write'
$env:K6_PROMETHEUS_RW_TREND_STATS = 'p(95),p(99),avg,max'
$env:K6_WEB_DASHBOARD = 'true'

$Compose = @('compose', '-p', 'petcare-perf', '-f', (Join-Path $Root 'docker-compose.yml'),
    '-f', (Join-Path $Perf 'docker-compose.perf.yml'), '-f', (Join-Path $Here 'docker-compose.pref.yml'))

# docker / k6 ghi tiến độ ra stderr: với 'Stop', PowerShell 5.1 biến mỗi dòng thành lỗi khi stderr bị chuyển hướng
function Invoke-Native([string] $Exe, [string[]] $Arguments) {
    $ErrorActionPreference = 'Continue'
    & $Exe @Arguments 2>&1 | ForEach-Object { "$_" } | Out-Host
    if ($LASTEXITCODE -ne 0) { throw "$Exe $($Arguments -join ' ') thất bại ($LASTEXITCODE)" }
}
function Invoke-Sql([string] $Sql) { Invoke-Native 'docker' @('exec', $Pg, 'psql', '-U', 'postgres', '-d', 'petcare', '-q', '-c', $Sql) }
function Get-EpochNow { return [double]([DateTimeOffset]::UtcNow.ToUnixTimeMilliseconds()) / 1000 }

$batch = (Get-Date).ToString('yyyyMMdd-HHmm')
$built = $NoBuild.IsPresent
foreach ($case in $CaseList) {
    Write-Host "=== $case $((Get-Date).ToString('HH:mm:ss'))"
    Invoke-Native 'docker' ($Compose + @('down', '-v', '--remove-orphans'))
    $up = $Compose + @('up', '-d'); if (-not $built) { $up += '--build' }
    Invoke-Native 'docker' ($up + @('postgres', 'redis', 'mailpit', 'backend', 'prometheus'))
    $built = $true
    Invoke-Native 'python' @((Join-Path $Here 'seed_pref.py'))
    Invoke-Sql 'CREATE EXTENSION IF NOT EXISTS pg_stat_statements'

    $dir = Join-Path $ResultsRoot "${batch}_${case}_${Vus}vu$Suffix"
    New-Item -ItemType Directory -Force -Path $dir | Out-Null
    $battery = Get-CimInstance Win32_Battery -ErrorAction SilentlyContinue | Select-Object -First 1
    @("thoi_diem = $((Get-Date).ToString('yyyy-MM-dd HH:mm:ss zzz'))", "commit    = $(& git rev-parse --short HEAD)",
        "kich_ban  = $case", "ma_nguon  = $(@(& git status --porcelain -- BE/src).Count) file BE/src khác commit", "tai       = $Vus VU; $Warmup / $Ramp / $Hold / $Down",
        "cau_hinh  = $(if ($BeCpus -eq '2.5') { 'C2' } else { 'C2 đổi CPU' }) (Hikari 30, BE $BeCpus CPU / 1280m), pg_stat_statements bật, lấy mẫu pg_stat_activity mỗi 2 giây",
        "java_opts = $(if ($env:BACKEND_JAVA_OPTS) { $env:BACKEND_JAVA_OPTS } else { 'mặc định của docker-compose.yml' })",
        "cam_sac   = $(-not $battery -or $battery.BatteryStatus -eq 2)") | Out-File (Join-Path $dir 'env.txt') -Encoding utf8

    # Biến thể sinh từ visit.js để hai kịch bản không lệch nhau; mẫu thay thế không khớp thì dừng
    $k6Dir = Join-Path $Here 'k6'
    $k6File = Join-Path $k6Dir "$case.js"
    if ($case -eq 'visit-khong-ngay') {
        $src = [IO.File]::ReadAllText((Join-Path $k6Dir 'visit.js'))
        $new = $src.Replace("['chua-xong', 'theo-ngay']", "['chua-xong']").Replace('Math.random() < 0.3', 'false')
        if ($new.Contains("'chua-xong', 'theo-ngay'") -or $new.Contains('Math.random() < 0.3') -or $new -eq $src) { throw 'visit.js đã đổi, sửa lại phép thay' }
        $k6File = Join-Path $k6Dir '_visit-khong-ngay.tmp.js'
        [IO.File]::WriteAllText($k6File, $new)
    }

    if ($case -eq 'visit-phan-trang') {
        $src = [IO.File]::ReadAllText((Join-Path $k6Dir 'visit.js'))
        $new = $src.Replace('{ date: vnToday() }', '{ date: vnToday(), page: 0, size: 20 }')
        if ($new -eq $src) { throw 'visit.js đã đổi, sửa lại phép thay' }
        $k6File = Join-Path $k6Dir '_visit-phan-trang.tmp.js'
        [IO.File]::WriteAllText($k6File, $new)
    }

    # Mẫu phiên Postgres, chạy ngay trong container
    $sampler = Join-Path $Here 'pg-activity.sql'
    Invoke-Native 'docker' @('cp', $sampler, "${Pg}:/tmp/pg-activity.sql")
    Invoke-Sql 'SELECT pg_stat_statements_reset()'
    Invoke-Native 'docker' @('exec', '-d', '-e', 'PGAPPNAME=pref-sampler', $Pg, 'sh', '-c',
        'psql -U postgres -d petcare -q -A -t -f /tmp/pg-activity.sql > /tmp/pg-activity.tsv 2>&1')
    $cpuFile = Join-Path $dir 'host-cpu.txt'
    $cpuJob = Start-Job -ArgumentList $cpuFile -ScriptBlock { param($f) while ($true) {
            Add-Content -Path $f -Value (Get-CimInstance Win32_PerfFormattedData_PerfOS_Processor -Filter "Name='_Total'").PercentProcessorTime
            Start-Sleep -Seconds 5 } }
    # CPU (% của 1 luồng) và RAM từng container + k6, khoảng 10 giây một mẫu; collect_metrics.py đọc containers.csv
    $usageJob = Start-Job -ArgumentList (Join-Path $dir 'containers.csv') -ScriptBlock { param($f)
        Set-Content -Path $f -Value 'epoch,container,cpu_percent,mem_usage' -Encoding utf8
        $last = $null
        while ($true) {
            $epoch = [DateTimeOffset]::UtcNow.ToUnixTimeSeconds()
            $lines = @(& docker stats --no-stream --format '{{.Name}},{{.CPUPerc}},{{.MemUsage}}' petcare-perf-api petcare-perf-postgres petcare-perf-redis petcare-perf-prometheus 2>$null)
            $k = Get-Process k6 -ErrorAction SilentlyContinue | Sort-Object WorkingSet64 -Descending | Select-Object -First 1
            if ($k) {
                $now = Get-Date; $sec = $k.TotalProcessorTime.TotalSeconds
                if ($last -and $last.id -eq $k.Id) {
                    $pct = [math]::Round(100 * ($sec - $last.sec) / ($now - $last.at).TotalSeconds, 1).ToString([Globalization.CultureInfo]::InvariantCulture)
                    $lines += "k6,$pct,$([int]($k.WorkingSet64 / 1MB))MiB"
                }
                $last = @{ id = $k.Id; sec = $sec; at = $now }
            }
            foreach ($l in $lines) { Add-Content -Path $f -Value "$epoch,$($l -replace '%', '')" -Encoding utf8 }
            Start-Sleep -Seconds 8
        } }
    try {
        $env:K6_WEB_DASHBOARD_EXPORT = Join-Path $dir 'report.html'
        $t0 = Get-EpochNow
        $ErrorActionPreference = 'Continue'
        & k6 run --quiet --tag "testid=$(Split-Path $dir -Leaf)" -e "OUT_DIR=$($dir -replace '\\', '/')" --out experimental-prometheus-rw `
            -e "VUS=$Vus" -e "WARMUP=$Warmup" -e "RAMP=$Ramp" -e "HOLD=$Hold" -e "DOWN=$Down" -e "ANY_TIME=$([int]$AnyTime.IsPresent)" $k6File 2>&1 |
            ForEach-Object { "$_" } | Out-File (Join-Path $dir 'k6.log') -Encoding utf8
        $code = $LASTEXITCODE
        $ErrorActionPreference = 'Stop'
        $t1 = Get-EpochNow
    } finally {
        Stop-Job $cpuJob, $usageJob; Remove-Job $cpuJob, $usageJob -Force
        if ($k6File -like '*.tmp.js') { Remove-Item $k6File }
    }
    Invoke-Sql "SELECT count(pg_terminate_backend(pid)) FROM pg_stat_activity WHERE application_name = 'pref-sampler'"
    Invoke-Native 'docker' @('cp', "${Pg}:/tmp/pg-activity.tsv", (Join-Path $dir 'pg-activity.tsv'))
    Invoke-Sql ("COPY (SELECT calls, round(total_exec_time::numeric, 1) AS total_ms, round(mean_exec_time::numeric, 3) AS mean_ms, rows, " +
        "regexp_replace(query, '\s+', ' ', 'g') AS query FROM pg_stat_statements s JOIN pg_database d ON d.oid = s.dbid " +
        "WHERE d.datname = 'petcare' ORDER BY total_exec_time DESC) TO '/tmp/pgss.tsv' WITH (FORMAT csv, DELIMITER E'\t', HEADER)")
    Invoke-Native 'docker' @('cp', "${Pg}:/tmp/pgss.tsv", (Join-Path $dir 'pgss.tsv'))

    $s = @(Get-Content $cpuFile | Where-Object { $_ -match '^\d+$' } | ForEach-Object { [int]$_ }) | Measure-Object -Average -Maximum
    ([ordered]@{ start = $t0; end = $t1; host_cpu_avg = [math]::Round($s.Average, 1); host_cpu_max = $s.Maximum; host_cpu_samples = $s.Count } |
        ConvertTo-Json) | Out-File (Join-Path $dir 'window.json') -Encoding utf8
    if ($code -notin @(0, 99)) { throw "k6 lỗi ở $case (mã $code), xem $dir\k6.log" } # 99 = trượt ngưỡng, vẫn hợp lệ
    Start-Sleep -Seconds 10
    Invoke-Native 'python' @((Join-Path $Perf 'collect_metrics.py'), $dir)
    Invoke-Native 'python' @((Join-Path $Here 'timeline.py'), $dir) # trước khi volume Prometheus bị xóa ở lần sau
    Write-Host "=== xong $case, k6 exit $code $((Get-Date).ToString('HH:mm:ss'))"
}
