<#
.SYNOPSIS
  Đo performance từng module theo pref_test/scenarioes: dựng stack petcare-perf (C2), seed, tạo token, chạy k6, gom số liệu.

.EXAMPLE
  # Chạy thử 1 VU cả 9 module trên một lần seed (bắt buộc đạt trước khi đo)
  .\docs\testcases\be\pref_test\scripts\run-module.ps1 -Module all -Smoke -Reset

.EXAMPLE
  # Đo một module: 500 VU, giữ 15 phút
  .\docs\testcases\be\pref_test\scripts\run-module.ps1 -Module catalog -Reset

.EXAMPLE
  # Đo cả 9 module, seed lại trước mỗi module (khoảng 3-4 giờ)
  .\docs\testcases\be\pref_test\scripts\run-module.ps1 -Module all -Reset

.NOTES
  -Reset XÓA volume của project `petcare-perf` (dữ liệu, số liệu Prometheus / Grafana của các lần đo trước). Không đụng stack
  dev. Không có -Reset thì dùng lại DB đang có, chỉ hợp cho chạy thử.
#>
param(
    [Parameter(Mandatory = $true)]
    [ValidateSet('all', 'catalog', 'content', 'identity', 'customer', 'appointment', 'visit', 'boarding', 'shop', 'payment')]
    [string] $Module,
    [switch] $Smoke,
    [switch] $Reset,
    [int] $Vus = 500,
    [string] $Warmup = '1m',
    [string] $Ramp = '2m',
    [string] $Hold = '15m',
    [string] $Down = '1m',
    [switch] $NoBuild,
    # Trần CPU container backend. Khác 2.5 là khác cấu hình C2: đặt kèm -Suffix để không lẫn với số liệu cũ
    [string] $BeCpus = '2.5',
    # visit: GET /visits?date= gửi thêm page=0&size=20 (ADR-0180)
    [switch] $VisitPaged,
    # Đuôi tên thư mục kết quả
    [string] $Suffix = '',
    # Bỏ kiểm tra khung giờ 08:00-22:30 (kết quả không dùng cho báo cáo)
    [switch] $AnyTime
)

$ErrorActionPreference = 'Stop'
$Here = $PSScriptRoot
$Root = (Resolve-Path (Join-Path $Here '..\..\..\..\..')).Path
$Perf = Join-Path $Root 'BE\scripts\perf'
$ResultsRoot = Join-Path (Split-Path $Here -Parent) 'results'
Set-Location $Root

if (-not (Test-Path (Join-Path $Root '.env'))) { throw 'Thiếu .env ở gốc repo: copy .env.example .env (docker compose cần JWT_SECRET).' }
if (-not (Get-Command k6 -ErrorAction SilentlyContinue)) { throw 'Không thấy k6: choco install k6.' }

# Đọc trước ghi sau (00-tong-quan §2)
$Modules = if ($Module -eq 'all') { @('catalog', 'content', 'identity', 'customer', 'appointment', 'visit', 'boarding', 'shop', 'payment') } else { @($Module) }
if (-not $Smoke -and -not $Reset) {
    Write-Host 'CẢNH BÁO: không có -Reset, module này chịu dữ liệu của lần chạy trước (00-tong-quan §2).' -ForegroundColor Yellow
}

# ---------------------------------------------------------------- cấu hình C2
$env:PERF_POOL_SIZE = '30'
$env:PERF_BACKEND_CPUS = $BeCpus
$env:BACKEND_CPUS = $BeCpus
$env:BACKEND_MEM_LIMIT = '1280m'
$env:PERF_RATE_LIMIT_ENABLED = 'false'
$env:PERF_PG_PRELOAD = ''

$Compose = @('compose', '-p', 'petcare-perf', '-f', (Join-Path $Root 'docker-compose.yml'),
    '-f', (Join-Path $Perf 'docker-compose.perf.yml'), '-f', (Join-Path $Here 'docker-compose.pref.yml'))
$Services = @('postgres', 'redis', 'mailpit', 'backend', 'prometheus', 'grafana')

function Invoke-Docker([string[]] $Arguments) {
    & docker @Arguments
    if ($LASTEXITCODE -ne 0) { throw "docker $($Arguments -join ' ') thất bại ($LASTEXITCODE)" }
}

$script:Built = $NoBuild.IsPresent
function Start-Stack([bool] $Clean) {
    if ($Clean) {
        Write-Host '» Xóa stack petcare-perf kể cả volume …'
        Invoke-Docker ($Compose + @('down', '-v', '--remove-orphans'))
    }
    $up = $Compose + @('up', '-d')
    if (-not $script:Built) { $up += '--build' }
    Invoke-Docker ($up + $Services)
    $script:Built = $true
    # Seed khi DB trắng, xuất id, tạo token khi token cũ không dùng được
    & python (Join-Path $Here 'seed_pref.py')
    if ($LASTEXITCODE -ne 0) { throw 'seed_pref.py thất bại' }
}

function Get-EpochNow { return [double]([DateTimeOffset]::UtcNow.ToUnixTimeMilliseconds()) / 1000 }

function Write-EnvFile([string] $Dir, [string] $Name) {
    $cs = Get-CimInstance Win32_ComputerSystem
    $cpu = Get-CimInstance Win32_Processor | Select-Object -First 1
    $battery = Get-CimInstance Win32_Battery -ErrorAction SilentlyContinue | Select-Object -First 1
    $power = if (-not $battery) { 'không có pin' } elseif ($battery.BatteryStatus -eq 2) { 'cắm sạc' } else { 'CHẠY PIN - không dùng cho báo cáo' }
    @(
        "thoi_diem   = $((Get-Date).ToString('yyyy-MM-dd HH:mm:ss zzz'))",
        "commit      = $((& git rev-parse --short HEAD) -join '') (branch $((& git rev-parse --abbrev-ref HEAD) -join ''))",
        "git_status  = $(if (& git status --porcelain) { 'có thay đổi chưa commit' } else { 'sạch' })",
        "module      = $Name",
        "tai         = $(if ($Smoke) { 'chạy thử 1 VU' } else { "$Vus VU; $Warmup / $Ramp / $Hold / $Down" })",
        "cau_hinh    = $(if ($BeCpus -eq '2.5') { 'C2' } else { 'C2 đổi CPU' }) (Hikari 30, BE $BeCpus CPU / 1280m), rate limit tắt, job nền mặc định",
        "ma_nguon    = $(@(& git status --porcelain -- BE/src/main).Count) file BE/src/main khác commit",
        "phan_trang  = $(if ($Name -eq 'visit') { "GET /visits?date= $(if ($VisitPaged) { 'có page=0&size=20' } else { 'không phân trang' })" } else { '-' })",
        "seed_lai    = $Reset",
        "k6          = $((& k6 version) -join ' ')",
        "may         = $($cpu.Name), $($cpu.NumberOfLogicalProcessors) luồng, $([math]::Round($cs.TotalPhysicalMemory / 1GB, 1)) GB RAM",
        "docker_vm   = $((& docker info --format '{{.NCPU}} CPU, {{.MemTotal}} B') -join ' ')",
        "nguon_dien  = $power"
    ) | Out-File -FilePath (Join-Path $Dir 'env.txt') -Encoding utf8
}

function Start-HostCpuSampler([string] $File) {
    return Start-Job -ArgumentList $File -ScriptBlock {
        param($f)
        while ($true) {
            Add-Content -Path $f -Value (Get-CimInstance Win32_PerfFormattedData_PerfOS_Processor -Filter "Name='_Total'").PercentProcessorTime
            Start-Sleep -Seconds 5
        }
    }
}

function Write-Window([string] $Dir, [double] $Start, [double] $End, [string] $CpuFile) {
    $samples = @()
    if (Test-Path $CpuFile) { $samples = @(Get-Content $CpuFile | Where-Object { $_ -match '^\d+$' } | ForEach-Object { [int]$_ }) }
    $avg = $null; $max = $null
    if ($samples.Count -gt 0) {
        $m = $samples | Measure-Object -Average -Maximum
        $avg = [math]::Round($m.Average, 1); $max = $m.Maximum
    }
    ([ordered]@{ start = $Start; end = $End; host_cpu_avg = $avg; host_cpu_max = $max; host_cpu_samples = $samples.Count } |
        ConvertTo-Json) | Out-File -FilePath (Join-Path $Dir 'window.json') -Encoding utf8
    if ($null -ne $avg -and $avg -gt 90) {
        Write-Host "  CẢNH BÁO: CPU máy chạy k6 trung bình $avg % > 90 %, lần đo không hợp lệ (00-tong-quan §7)" -ForegroundColor Yellow
    }
}

function Invoke-K6([string] $Dir, [string] $Name, [string] $TestId) {
    # k6 ghi tiến độ ra stderr: với 'Stop', PowerShell 5.1 biến mỗi dòng thành lỗi dừng script
    $ErrorActionPreference = 'Continue'
    $env:BASE_URL = 'http://localhost:8083'
    $env:K6_PROMETHEUS_RW_SERVER_URL = 'http://localhost:9092/api/v1/write'
    $env:K6_PROMETHEUS_RW_TREND_STATS = 'p(95),p(99),avg,max'
    $k6Args = @('run', '--tag', "testid=$TestId", '-e', "OUT_DIR=$($Dir -replace '\\', '/')")
    if ($Smoke) {
        $k6Args += @('-e', 'SMOKE=1', '-e', 'THINK_MIN=0.05', '-e', 'THINK_MAX=0.1', '-e', 'DEBUG=1')
    } else {
        $env:K6_WEB_DASHBOARD = 'true'
        $env:K6_WEB_DASHBOARD_EXPORT = (Join-Path $Dir 'report.html')
        $k6Args += @('--out', 'experimental-prometheus-rw', '-e', "VUS=$Vus", '-e', "WARMUP=$Warmup", '-e', "RAMP=$Ramp",
            '-e', "HOLD=$Hold", '-e', "DOWN=$Down")
        if ($AnyTime) { $k6Args += @('-e', 'ANY_TIME=1') }
    }
    $k6File = Join-Path $Here "k6\$Name.js"
    if ($Name -eq 'visit' -and $VisitPaged) {
        # Sinh từ visit.js để hai kịch bản không lệch nhau; mẫu thay thế không khớp thì dừng
        $src = [IO.File]::ReadAllText($k6File)
        $new = $src.Replace('{ date: vnToday() }', '{ date: vnToday(), page: 0, size: 20 }')
        if ($new -eq $src) { throw 'visit.js đã đổi, sửa lại phép thay' }
        $k6File = Join-Path $Here 'k6\_visit-phan-trang.tmp.js'
        [IO.File]::WriteAllText($k6File, $new)
    }
    & k6 @k6Args $k6File 2>&1 | ForEach-Object { "$_" } | Tee-Object -Variable lines | Out-Host
    $exit = $LASTEXITCODE
    if ($k6File -like '*.tmp.js') { Remove-Item $k6File }
    $lines | Out-File -FilePath (Join-Path $Dir 'k6.log') -Encoding utf8
    return $exit
}

# ---------------------------------------------------------------- chạy
$batch = (Get-Date).ToString('yyyyMMdd-HHmm')
$failed = @()
$first = $true
foreach ($name in $Modules) {
    # Đo: seed lại trước MỖI module. Chạy thử: seed lại một lần
    Start-Stack ($Reset -and ($first -or -not $Smoke))
    $first = $false

    $testId = "${batch}_${name}_$(if ($Smoke) { 'smoke' } else { "${Vus}vu" })$Suffix"
    $dir = Join-Path $ResultsRoot $testId
    New-Item -ItemType Directory -Force -Path $dir | Out-Null
    Write-EnvFile $dir $name
    Write-Host "» $name → $dir"
    $cpuFile = Join-Path $dir 'host-cpu.txt'
    $sampler = Start-HostCpuSampler $cpuFile
    try {
        $t0 = Get-EpochNow
        $code = Invoke-K6 $dir $name $testId
        $t1 = Get-EpochNow
    } finally {
        Stop-Job $sampler; Remove-Job $sampler -Force
    }
    Write-Window $dir $t0 $t1 $cpuFile

    # 99 = trượt ngưỡng: vẫn là kết quả hợp lệ. Mã khác là lỗi script / môi trường: dừng cả lô
    if ($code -eq 99) { $failed += "$name (trượt ngưỡng)" }
    elseif ($code -ne 0) { throw "k6 lỗi ở $name (mã $code), xem $dir\k6.log" }

    if (-not $Smoke) {
        Start-Sleep -Seconds 10 # Prometheus nhận lô remote-write cuối
        & python (Join-Path $Perf 'collect_metrics.py') $dir
        if ($LASTEXITCODE -ne 0) { Write-Host "  collect_metrics.py lỗi cho $name" -ForegroundColor Yellow }
        if ($name -in @('visit', 'shop')) { & python (Join-Path $Here 'timeline.py') $dir } # diễn biến mỗi 3 phút
    }
    if ($name -eq 'payment') {
        & python (Join-Path $Here 'seed_pref.py') --doi-soat (Join-Path $dir 'doi-soat.txt')
        if ($LASTEXITCODE -ne 0) { $failed += 'payment (đối soát có lệch, xem doi-soat.txt)' }
    }
}

Write-Host ''
if ($failed.Count -gt 0) {
    Write-Host 'Chưa đạt:' -ForegroundColor Yellow
    $failed | ForEach-Object { Write-Host "  - $_" -ForegroundColor Yellow }
    exit 1
}
Write-Host 'Mọi module đạt.' -ForegroundColor Green
