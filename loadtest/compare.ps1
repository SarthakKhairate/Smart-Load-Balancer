# Compares balancing algorithms under identical load while ONE backend is artificially slow.
# Usage (PowerShell, from anywhere):  .\compare.ps1 -Password "your-admin-password"
# Needs: k6 installed (winget install k6), lb-service + 3 backends running.
param(
  [Parameter(Mandatory=$true)][string]$Password,
  [string]$Base = "http://localhost:8000",
  [string]$Duration = "30s",
  [int]$Vus = 50,
  [int]$SlowMs = 300,
  [string[]]$Algorithms = @("round-robin","least-connections","power-of-two","latency-aware","weighted-round-robin")
)
Set-Location $PSScriptRoot
if (-not (Get-Command k6 -ErrorAction SilentlyContinue)) { throw "k6 not found. Install it first: winget install k6" }
New-Item -ItemType Directory -Force results | Out-Null

$r = Invoke-RestMethod -Method Post "$Base/api/auth/login" -ContentType "application/json" -Body (@{username="admin";password=$Password} | ConvertTo-Json)
$h = @{ Authorization = "Bearer $($r.token)" }
$slow = (Invoke-RestMethod "$Base/api/servers" -Headers $h)[0]
Write-Host "Making $($slow.url) slow (+$SlowMs ms) for the whole comparison"
Invoke-RestMethod -Method Post "$Base/api/servers/$($slow.id)/chaos?latencyMs=$SlowMs" -Headers $h | Out-Null

try {
  foreach ($a in $Algorithms) {
    Write-Host "`n=== $a ==="
    Invoke-RestMethod -Method Put -Uri "$Base/api/algorithm" -Headers $h -ContentType "application/json" -Body (@{name=$a} | ConvertTo-Json) | Out-Null
    Start-Sleep -Seconds 2
    k6 run -e BASE=$Base -e VUS=$Vus -e DURATION=$Duration -e OUT="results/$a.json" steady.js | Out-Null
  }
} finally {
  Invoke-RestMethod -Method Post "$Base/api/servers/$($slow.id)/chaos" -Headers $h | Out-Null   # always reset the slow backend
}

$rows = foreach ($a in $Algorithms) {
  $j = Get-Content "results/$a.json" -Raw | ConvertFrom-Json
  [pscustomobject]@{ Algorithm=$a; ReqPerSec=[math]::Round($j.rps,1); p50_ms=[math]::Round($j.p50,1); p95_ms=[math]::Round($j.p95,1); p99_ms=[math]::Round($j.p99,1); FailedPct=[math]::Round($j.failed*100,2) }
}
$rows | Format-Table -AutoSize
$md = @("| Algorithm | req/s | p50 ms | p95 ms | p99 ms | failed % |", "|---|---|---|---|---|---|")
foreach ($x in $rows) { $md += "| $($x.Algorithm) | $($x.ReqPerSec) | $($x.p50_ms) | $($x.p95_ms) | $($x.p99_ms) | $($x.FailedPct) |" }
$md | Set-Content results/comparison.md
Write-Host "Saved results/comparison.md  (one backend +$SlowMs ms, $Vus VUs, $Duration per algorithm)"
