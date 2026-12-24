<#
.SYNOPSIS
  Kiểm chứng vì sao visit chậm, backend 2,5 CPU. Mỗi phép chỉ đổi MỘT yếu tố so với mốc, rồi chấm theo tiêu chí trong
  kiem_chung.py. Chạy lần lượt (không song song), khoảng 24 phút mỗi phép.

.EXAMPLE
  powershell -File docs\testcases\be\pref_test\scripts\kiem-chung-visit.ps1 -Plan
  powershell -File docs\testcases\be\pref_test\scripts\kiem-chung-visit.ps1 -Tests phan-trang-300
  powershell -File docs\testcases\be\pref_test\scripts\kiem-chung-visit.ps1

.NOTES
  phan-trang-300   visit gửi page=0&size=20, 300 VU. Mốc: 20261224-0801_visit_300vu
  phan-trang-500   như trên, 500 VU.                 Mốc: 20261223-2031_visit_500vu
  parallel-gc-500  không phân trang, đổi Serial GC -> Parallel GC, 500 VU. Mốc: 20261223-2031_visit_500vu
  XÓA volume của project `petcare-perf` trước mỗi phép (run-shop-visit.ps1). Không đụng stack dev.
#>
param(
    [string] $Tests = 'phan-trang-300,phan-trang-500,parallel-gc-500',
    # Đo lại mốc ngay trước mỗi phép thay vì dùng mốc cũ: chắc hơn, thời gian gấp đôi
    [switch] $DoiChung,
    # Chỉ in kế hoạch và kiểm điều kiện, không đo
    [switch] $Plan
)
$ErrorActionPreference = 'Stop'
$Here = $PSScriptRoot
$Results = Join-Path (Split-Path $Here -Parent) 'results'
$BeCpus = '2.5'
$BaseOpts = '-XX:MaxRAMPercentage=60 -XX:InitialRAMPercentage=25 -XX:+ExitOnOutOfMemoryError' # như docker-compose.yml
$All = [ordered]@{
    'phan-trang-300'  = @{ Case = 'visit-phan-trang'; Vus = 300; Opts = $BaseOpts; Base = '20261224-0801_visit_300vu' }
    'phan-trang-500'  = @{ Case = 'visit-phan-trang'; Vus = 500; Opts = $BaseOpts; Base = '20261223-2031_visit_500vu' }
    'parallel-gc-500' = @{ Case = 'visit'; Vus = 500; Opts = "$BaseOpts -XX:+UseParallelGC"; Base = '20261223-2031_visit_500vu' }
}
$List = @($Tests -split ',' | ForEach-Object { $_.Trim() } | Where-Object { $_ })
foreach ($t in $List) { if (-not $All.Contains($t)) { throw "Không có phép $t. Chọn: $($All.Keys -join ', ')" } }

function Assert-Ready {
    $b = Get-CimInstance Win32_Battery -ErrorAction SilentlyContinue | Select-Object -First 1
    if ($b -and $b.BatteryStatus -eq 1) { throw 'Máy đang chạy pin: cắm sạc rồi đo, nếu không CPU bị giảm xung' }
    if (Get-Process k6 -ErrorAction SilentlyContinue) { throw 'Đang có k6 khác chạy' }
    $ErrorActionPreference = 'Continue'
    $other = @(docker ps --format '{{.Names}}' 2>$null | Where-Object { $_ -notlike 'petcare-perf-*' })
    if ($LASTEXITCODE -ne 0) { throw 'Docker chưa chạy' }
    if ($other) { Write-Host "CẢNH BÁO: container khác đang chạy, có thể tranh CPU: $($other -join ', ')" }
}
function Invoke-Load([string] $Case, [int] $Vus, [string] $Opts, [string] $Suffix) {
    $env:BACKEND_JAVA_OPTS = $Opts
    & (Join-Path $Here 'run-shop-visit.ps1') -Cases $Case -Vus $Vus -BeCpus $BeCpus -Suffix $Suffix | Out-Host
    $dir = Get-ChildItem $Results -Directory -Filter "*_${Case}_${Vus}vu$Suffix" | Sort-Object Name | Select-Object -Last 1
    if (-not $dir -or -not (Test-Path (Join-Path $dir.FullName 'timeline.txt'))) { throw "Không thấy kết quả của $Case $Vus VU" }
    return $dir.FullName
}

$runs = $List.Count * $(if ($DoiChung) { 2 } else { 1 })
$end = (Get-Date).AddMinutes(24 * $runs)
Write-Host "Backend $BeCpus CPU, $runs lần đo, khoảng $(24 * $runs) phút, xong khoảng $($end.ToString('HH:mm dd/MM'))"
foreach ($t in $List) { $x = $All[$t]; Write-Host ("  {0,-16} {1} {2} VU | mốc {3} | {4}" -f $t, $x.Case, $x.Vus, $(if ($DoiChung) { 'đo lại' } else { $x.Base }), $x.Opts) }
foreach ($t in $List) { if (-not $DoiChung -and -not (Test-Path (Join-Path $Results "$($All[$t].Base)\timeline.txt"))) { throw "Thiếu mốc $($All[$t].Base): thêm -DoiChung" } }
Assert-Ready
# k6 chỉ nhận khung 08:00-22:30; kiểm trước để không hỏng giữa chừng
if ((Get-Date).TimeOfDay -lt [TimeSpan]'08:00' -or $end.Date -ne (Get-Date).Date -or $end.TimeOfDay -gt [TimeSpan]'22:30') {
    $late = 'Không kịp trong khung 08:00-22:30: bớt phép bằng -Tests hoặc chạy lúc khác'
    if ($Plan) { Write-Host "CẢNH BÁO: $late" } else { throw $late }
}
if ($Plan) { return }

$old = $env:BACKEND_JAVA_OPTS
try {
    foreach ($t in $List) {
        Assert-Ready
        $x = $All[$t]
        $base = Join-Path $Results $x.Base
        if ($DoiChung) { $base = Invoke-Load 'visit' $x.Vus $BaseOpts "_moc-$t" }
        $new = Invoke-Load $x.Case $x.Vus $x.Opts "_kc-$t"
        $ErrorActionPreference = 'Continue'
        & python (Join-Path $Here 'kiem_chung.py') $t $new $base | Out-Host
        if ($LASTEXITCODE -ne 0) { throw "Chấm $t thất bại" }
        $ErrorActionPreference = 'Stop'
    }
} finally { $env:BACKEND_JAVA_OPTS = $old }
