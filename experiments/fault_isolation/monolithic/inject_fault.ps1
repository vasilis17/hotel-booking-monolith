$ErrorActionPreference = "Stop"

$container = "hotel-postgres"
$root = (Resolve-Path "$PSScriptRoot\..\..\..").Path

$outputDir = Join-Path $root "results\smoke_tests\monolithic\fault_isolation"

New-Item -ItemType Directory -Force -Path $outputDir | Out-Null

$runId = Get-Date -Format "yyyyMMdd_HHmmss"
$outputFile = Join-Path $outputDir "fault_events_$runId.csv"

function Write-FaultEvent {
    param([string]$Event)

    $timestamp = [DateTimeOffset]::Now

    [PSCustomObject]@{
        Timestamp = $timestamp.ToString("o")
        Epoch_ms = $timestamp.ToUnixTimeMilliseconds()
        Event = $Event
        Container = $container
    } | Export-Csv -Path $outputFile -Append -NoTypeInformation -Encoding UTF8

    Write-Host "$timestamp - $Event"
}

$state = docker inspect --format "{{.State.Running}}" $container

if ($LASTEXITCODE -ne 0 -or $state -ne "true") {
    throw "PostgreSQL container is not running."
}

Write-FaultEvent "EXPERIMENT_STARTED"

$restoreRequired = $false

try {
    Start-Sleep -Seconds 45

    $restoreRequired = $true

    Write-FaultEvent "FAULT_REQUESTED"

    docker stop $container

    if ($LASTEXITCODE -ne 0) {
        throw "Container stop failed."
    }

    Write-FaultEvent "CONTAINER_STOPPED"

    Start-Sleep -Seconds 45

    Write-FaultEvent "RECOVERY_REQUESTED"

    docker start $container

    if ($LASTEXITCODE -ne 0) {
        throw "Container start failed."
    }

    $restoreRequired = $false

    Write-FaultEvent "CONTAINER_STARTED"
}
finally {
    if ($restoreRequired) {
        docker start $container

        if ($LASTEXITCODE -eq 0) {
            Write-FaultEvent "EMERGENCY_RESTART"
        }
        else {
            Write-Warning "Restart failed. Check PostgreSQL manually."
        }
    }
}

Write-FaultEvent "FAULT_SCRIPT_COMPLETED"

Write-Host "Results: $outputFile"
