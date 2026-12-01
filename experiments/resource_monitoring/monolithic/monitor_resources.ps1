param(
    [int]$DurationSeconds = 80,
    [int]$IntervalSeconds = 2
)

$ErrorActionPreference = "Stop"

$root = (Resolve-Path "$PSScriptRoot\..\..\..").Path

$outputDir = Join-Path $root "results\smoke_tests\monolithic\resource_usage"

New-Item -ItemType Directory -Force -Path $outputDir | Out-Null

$backendPid = (Get-NetTCPConnection -LocalPort 8080 -State Listen | Select-Object -First 1).OwningProcess

$logicalCores = [Environment]::ProcessorCount

$runId = Get-Date -Format "yyyyMMdd_HHmmss"

$javaCsv = Join-Path $outputDir "java_resources_$runId.csv"
$dockerCsv = Join-Path $outputDir "postgres_resources_$runId.csv"

$previousCpu = (Get-Process -Id $backendPid).CPU

$timer = [System.Diagnostics.Stopwatch]::StartNew()
$previousTime = $timer.Elapsed.TotalSeconds

Write-Host "Monitoring started..." -ForegroundColor Green

while ($timer.Elapsed.TotalSeconds -lt $DurationSeconds) {

    Start-Sleep -Seconds $IntervalSeconds

    $process = Get-Process -Id $backendPid
    $currentTime = $timer.Elapsed.TotalSeconds
    $currentCpu = $process.CPU

    $elapsed = $currentTime - $previousTime

    $cpuSingleCore = (($currentCpu - $previousCpu) / $elapsed) * 100
    $cpuNormalized = $cpuSingleCore / $logicalCores

    $timestamp = (Get-Date).ToString("o")

    [PSCustomObject]@{
        Timestamp = $timestamp
        Elapsed_Seconds = [math]::Round($currentTime, 2)
        PID = $backendPid
        CPU_Normalized_Percent = [math]::Round($cpuNormalized, 4)
        CPU_Core_Percent = [math]::Round($cpuSingleCore, 4)
        RAM_MiB = [math]::Round($process.WorkingSet64 / 1MB, 2)
        Private_Memory_MiB = [math]::Round($process.PrivateMemorySize64 / 1MB, 2)
        Threads = $process.Threads.Count
    } | Export-Csv -Path $javaCsv -Append -NoTypeInformation -Encoding UTF8

    $previousCpu = $currentCpu
    $previousTime = $currentTime

    $dockerStats = docker stats hotel-postgres --no-stream --format "{{json .}}" | ConvertFrom-Json

    if ($LASTEXITCODE -ne 0 -or -not $dockerStats) {
        throw "Docker stats collection failed."
    }

    [PSCustomObject]@{
        Timestamp = (Get-Date).ToString("o")
        Elapsed_Seconds = [math]::Round($timer.Elapsed.TotalSeconds, 2)
        Container = $dockerStats.Name
        CPU_Percent = $dockerStats.CPUPerc
        Memory_Usage = $dockerStats.MemUsage
        Memory_Percent = $dockerStats.MemPerc
        Network_IO = $dockerStats.NetIO
        Block_IO = $dockerStats.BlockIO
        PIDs = $dockerStats.PIDs
    } | Export-Csv -Path $dockerCsv -Append -NoTypeInformation -Encoding UTF8

    Write-Host "Sample recorded at $timestamp"
}

$timer.Stop()

Write-Host "Monitoring completed." -ForegroundColor Green
Write-Host "Java results: $javaCsv"
Write-Host "PostgreSQL results: $dockerCsv"
