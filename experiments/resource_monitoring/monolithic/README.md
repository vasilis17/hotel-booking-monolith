# Monolithic Resource Usage Smoke Test

## 1. Purpose

This preliminary experiment validates the resource monitoring
procedure for the monolithic hotel booking application.

It supports the preparation of RQ3 (Scalability) by measuring
CPU and memory usage during a controlled HTTP workload.

This is a smoke test, not a final scalability experiment.

## 2. Experiment Environment

| Component | Configuration |
|---|---|
| Date | 2026-12-01 |
| Operating System | Windows 11 |
| Logical Processors | 16 |
| Java | 17.0.2 |
| Spring Boot | 4.1.1 |
| PostgreSQL | 15.20 |
| Database Container | hotel-postgres |
| JMeter | 5.6.3 |
| Backend Port | 8080 |
| Database Port | 5432 |
| Monitoring Tools | PowerShell and Docker Stats |

The Java backend runs directly on Windows, while PostgreSQL
runs inside a Docker container.

## 3. Workload Configuration

| Parameter | Value |
|---|---|
| HTTP Method | GET |
| Endpoint | /api/rooms |
| Concurrent Users | 50 |
| Ramp-up Period | 10 seconds |
| Test Duration | 60 seconds |
| Expected HTTP Status | 200 |
| Think Time | None |
| Execution Mode | Non-GUI |
| Number of Runs | 1 |

## 4. Monitoring Procedure

Resource monitoring started before the JMeter workload and
continued after its completion.

The monitoring script collects:

- Java CPU usage
- Java working set memory
- Java private memory
- Java thread count
- PostgreSQL container CPU usage
- PostgreSQL container memory usage
- Network and block I/O counters
- PostgreSQL container PIDs

The configured monitoring interval was 2 seconds.
The actual interval was longer because of collection overhead.

Only samples with timestamps inside the JMeter execution
window were selected for the load statistics.

## 5. Execution Timeline

All timestamps use local time (UTC+02:00).

| Event | Time |
|---|---|
| First Java Sample | 22:27:27.205 |
| First PostgreSQL Sample | 22:27:28.505 |
| JMeter Start | 22:27:40.467 |
| JMeter End | 22:28:40.731 |
| Last Java Sample | 22:28:45.852 |
| Last PostgreSQL Sample | 22:28:46.955 |

| Sample Count | Java | PostgreSQL |
|---|---:|---:|
| Total Samples | 25 | 25 |
| Load Samples | 18 | 19 |

## 6. Performance Results

| Metric | Result |
|---|---:|
| Total Requests | 82573 |
| Successful Requests | 82573 |
| Failed Requests | 0 |
| Error Rate | 0% |
| Throughput | 1373.8 requests/sec |
| Average Response Time | 33.2007 ms |
| Minimum Response Time | 5 ms |
| Maximum Response Time | 787 ms |
| P95 Response Time | 41 ms |
| P99 Response Time | 61 ms |
| Standard Deviation | 8.8346 ms |

Percentiles were calculated using the nearest-rank method.
Standard deviation was calculated using the population formula.

## 7. Java Resource Usage

### Idle Measurements

| Metric | Value |
|---|---:|
| Normalized CPU | 0.3202% |
| Working Set Memory | 279.18 MiB |
| Threads | 60 |

### Load Measurements

| Metric | Average | Minimum | Maximum |
|---|---:|---:|---:|
| Normalized CPU (%) | 24.0607 | 17.2143 | 28.5252 |
| Core-based CPU (%) | 384.9714 | 275.4288 | 456.4038 |
| Working Set Memory (MiB) | 258.30 | 249.93 | 259.86 |
| Private Memory (MiB) | 359.2133 | 355.93 | 359.69 |
| Threads | 96.5556 | 71 | 100 |

## 8. PostgreSQL Resource Usage

### Idle Measurements

| Metric | Backend Off | Backend Running |
|---|---:|---:|
| Core-based CPU (%) | 0.04 | 0.00 |
| Memory (MiB) | 27.91 | 51.88 |
| PIDs | 6 | 16 |

### Load Measurements

| Metric | Average | Minimum | Maximum |
|---|---:|---:|---:|
| Core-based CPU (%) | 57.2795 | 0.01 | 67.01 |
| Normalized CPU (%) | 3.58 | 0.0006 | 4.1881 |
| Memory (MiB) | 53.1126 | 51.97 | 53.76 |
| Memory Usage (%) | 0.6979 | 0.68 | 0.71 |
| PIDs | 16 | 16 | 16 |

## 9. Reproduction Instructions

Start Docker Desktop and the PostgreSQL container.
Start the monolithic Spring Boot application.
Verify that the backend is listening on port 8080.

From the project root, open two PowerShell windows.

In the first window, run:

```powershell
powershell.exe -NoProfile -ExecutionPolicy RemoteSigned -File ".\experiments\resource_monitoring\monolithic\monitor_resources.ps1" -DurationSeconds 80 -IntervalSeconds 2
```

After monitoring starts, run JMeter in the second window:

```powershell
jmeter -n -t "experiments\jmeter\monolithic\monolithic_resource_usage_smoke_test.jmx" -l "results\smoke_tests\monolithic\resource_usage\jmeter_resource_usage_$(Get-Date -Format 'yyyyMMdd_HHmmss').jtl"
```

JMeter must be available in PATH. Otherwise, use the full
path to jmeter.bat.

## 10. Results and Related Files

- Monitoring script: `monitor_resources.ps1`
- [JMeter Test Plan](../../jmeter/monolithic/monolithic_resource_usage_smoke_test.jmx)
- [Summary CSV](../../../results/smoke_tests/monolithic/resource_usage/monolithic_resource_usage_summary.csv)
- [Java Resource Samples](../../../results/smoke_tests/monolithic/resource_usage/java_resources_20261201_222725.csv)
- [PostgreSQL Resource Samples](../../../results/smoke_tests/monolithic/resource_usage/postgres_resources_20261201_222725.csv)

The raw JMeter results are stored locally in:

`results/smoke_tests/monolithic/resource_usage/jmeter_resource_usage_20261201_222738.jtl`

## 11. Limitations

- Only one read-only endpoint was tested.
- Only one workload level and one execution were used.
- No separate warm-up phase was performed.
- Horizontal scaling was not tested.
- Resource averages are arithmetic sample averages.
- CPU sampling intervals may partially overlap idle periods.
- Java and PostgreSQL use different monitoring mechanisms.
- CPU normalization uses 16 logical processors.
- Windows working set and Docker memory measurements are
  not directly equivalent.
- JMeter and the application run on the same host.
- The results do not establish maximum system capacity.

Final comparative experiments should use equivalent workloads,
consistent deployment conditions, repeated executions and
documented resource limits for both architectures.

## 12. Conclusion

The monitoring procedure successfully collected Java and
PostgreSQL resource measurements during the JMeter workload.

The application processed 82573 HTTP requests without errors,
with an average response time of 33.2007 ms.

The experiment confirms that the monitoring procedure is
operational and can support future comparative experiments.

No conclusions about relative architectural scalability
can be drawn from this smoke test alone.
