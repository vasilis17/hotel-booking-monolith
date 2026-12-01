# Monolithic Architecture - Fault Isolation Smoke Test

## 1. Objective

This experiment evaluates the behaviour of the monolithic hotel
booking application during a temporary database outage.

It is a preliminary experiment related to Research Question 4 (RQ4):
Fault Isolation.

The main objectives are to:

- Verify the fault injection mechanism.
- Measure API availability during a database outage.
- Record failed requests and response times.
- Measure the observed recovery time.
- Verify automatic application recovery.

## 2. Experimental Environment

| Component | Configuration |
|---|---|
| Operating System | Windows 11 |
| Architecture | Monolithic |
| Backend | Spring Boot 4.1.1 |
| Java | 17.0.2 |
| Database | PostgreSQL 15.20 |
| Database Container | hotel-postgres |
| Container Platform | Docker Desktop |
| Testing Tool | Apache JMeter 5.6.3 |
| Backend Port | 8080 |
| Database Port | 5432 |
| Experiment Date | 2026-12-01 |

## 3. Workload Configuration

| Parameter | Value |
|---|---|
| Thread Groups | 2 |
| Total Concurrent Users | 2 |
| Users per Endpoint | 1 |
| Ramp-up Period | 1 second |
| Test Duration | 180 seconds |
| Constant Timer | 1000 ms |
| Connection Timeout | 3000 ms |
| Response Timeout | 5000 ms |
| Expected HTTP Status | 200 |
| Execution Mode | Non-GUI |

The following endpoints were tested:

- GET /api/rooms
- GET /api/reviews/room/1

Both endpoints depend on the shared PostgreSQL database.

## 4. Experimental Methodology

Two executions were performed:

1. Baseline test without fault injection.
2. Fault isolation test with temporary database unavailability.

The fault injection script stops the local PostgreSQL container,
waits for approximately 45 seconds and restarts it.

The Spring Boot application remains running throughout the experiment.

The script records fault and recovery events with timestamps.

Requests are classified into three phases according to their
start timestamps:

- Normal: Before FAULT_REQUESTED.
- Fault: From FAULT_REQUESTED until CONTAINER_STARTED.
- Recovery: From CONTAINER_STARTED onwards.

## 5. Overall Results

| Metric | Baseline | Fault Injection |
|---|---:|---:|
| Total Requests | 351 | 269 |
| Successful Requests | 351 | 253 |
| Failed Requests | 0 | 16 |
| Availability (%) | 100 | 94.05 |
| Error Rate (%) | 0 | 5.95 |
| Average Response Time (ms) | 12 | 325 |
| Minimum Response Time (ms) | 6 | 6 |
| Maximum Response Time (ms) | 46 | 5015 |
| P95 Response Time (ms) | 20 | 5004 |
| Throughput (requests/sec) | 2.0 | 1.5 |

Overall average response times and throughput values are rounded
as reported by the JMeter console.

## 6. Endpoint Results

### Baseline

| Endpoint | Requests | Failed | Availability (%) | Average (ms) | P95 (ms) |
|---|---:|---:|---:|---:|---:|
| Rooms | 176 | 0 | 100 | 8.44 | 10 |
| Reviews | 175 | 0 | 100 | 17.13 | 22 |

### Fault Injection

| Endpoint | Requests | Failed | Availability (%) | Average (ms) | P95 (ms) |
|---|---:|---:|---:|---:|---:|
| Rooms | 135 | 8 | 94.07 | 321.80 | 5003 |
| Reviews | 134 | 8 | 94.03 | 328.83 | 5005 |

Both endpoints experienced failed requests during the database outage.

## 7. Results per Experimental Phase

| Metric | Normal | Fault | Recovery |
|---|---:|---:|---:|
| Total Requests | 110 | 16 | 143 |
| Successful Requests | 110 | 0 | 143 |
| Failed Requests | 0 | 16 | 0 |
| Availability (%) | 100 | 0 | 100 |
| Error Rate (%) | 0 | 100 | 0 |
| Average Response Time (ms) | 13.02 | 5010.56 | 41.29 |
| Minimum Response Time (ms) | 7 | 5003 | 6 |
| Maximum Response Time (ms) | 48 | 5015 | 2312 |
| P95 Response Time (ms) | 19 | 5015 | 18 |

All requests initiated during the fault phase failed.

All requests initiated during the recovery phase completed successfully.

## 8. Experiment Timeline

All timestamps are expressed in local time (UTC+02:00).

| Event | Timestamp |
|---|---|
| JMeter Started | 23:13:46.354 |
| Fault Script Started | 23:13:58.247 |
| Fault Requested | 23:14:43.279 |
| Container Stopped | 23:14:44.066 |
| Recovery Requested | 23:15:29.080 |
| Container Started | 23:15:29.630 |
| Rooms API First Successful Completion | 23:15:34.123 |
| Reviews API First Successful Completion | 23:15:34.134 |
| JMeter Completed | 23:16:46.097 |

## 9. Recovery Metrics

| Metric | Value |
|---|---:|
| Container Stop Duration | 787 ms |
| Observed Container Downtime | 45564 ms |
| Container Start Duration | 550 ms |
| Fault Request to Container Start | 46351 ms |
| Rooms API Recovery Time | 4493 ms |
| Reviews API Recovery Time | 4504 ms |
| Overall Observed Recovery Time | 4504 ms |

Recovery time is measured from the recorded container start event
until the completion of the first successful request initiated
after that event.

The overall observed recovery time is the maximum recovery time
across the two tested endpoints.

Both endpoints recovered without manually restarting the backend.

## 10. Metric Definitions

Availability is calculated as:

Availability (%) = Successful Requests / Total Requests * 100

Error Rate is calculated as:

Error Rate (%) = Failed Requests / Total Requests * 100

The P95 response time is calculated using the nearest-rank method.

Both successful and failed requests are included in response time
calculations.

Availability represents the proportion of successful requests,
not the proportion of elapsed time during which the system is available.

## 11. Reproduction Instructions

Prerequisites:

- Docker Desktop running.
- Local PostgreSQL test container running.
- Spring Boot backend running.
- Apache JMeter installed.
- No active database write operations.

The fault injection script is intended exclusively for the local
experimental environment.

Run the JMeter test plan in non-GUI mode.

For the baseline execution, do not run the fault injection script.

For the fault injection execution, start the script in a separate
PowerShell window immediately after JMeter starts.

Allow both processes to complete and verify that the database
and application are operational.

Use unique output filenames for each execution.

## 12. Experiment Files

Test plan:

[monolithic_fault_isolation_smoke_test.jmx](../../jmeter/monolithic/monolithic_fault_isolation_smoke_test.jmx)

Fault injection script:

[inject_fault.ps1](inject_fault.ps1)

Raw results:

- [Baseline JTL](../../../results/smoke_tests/monolithic/fault_isolation/jmeter_fault_isolation_20261201_230841.jtl)
- [Fault Injection JTL](../../../results/smoke_tests/monolithic/fault_isolation/jmeter_fault_isolation_20261201_231344.jtl)
- [Fault Events CSV](../../../results/smoke_tests/monolithic/fault_isolation/fault_events_20261201_231358.csv)

Processed results:

- [Summary CSV](../../../results/smoke_tests/monolithic/fault_isolation/monolithic_fault_isolation_summary.csv)

The summary CSV contains 92 metric records with no missing values.

## 13. Limitations

This experiment is a smoke test rather than a final comparative
evaluation.

Only two read-only endpoints were tested.

The workload consisted of two concurrent virtual users.

Only one execution of each scenario was analysed.

The fault affects a shared database rather than an individual
business module.

The container start event does not necessarily indicate that
PostgreSQL is immediately ready to accept connections.

The observed recovery time depends on request frequency,
response timeouts and database connection recovery.

Requests may start in one experimental phase and complete
in another.

The fault injection script started approximately 12 seconds
after JMeter, due to manual coordination.

The closed-loop workload produces fewer requests during slow
responses and timeouts. Therefore, request availability should
not be interpreted as time-based uptime.

The results cannot establish that the entire application becomes
unavailable during a database outage.

Equivalent fault scenarios and repeated experiments are required
before comparing the monolithic and microservices architectures.

## 14. Conclusion

The fault isolation smoke test was completed successfully.

The results demonstrate that both tested endpoints depend on
the availability of the shared PostgreSQL database.

During the fault phase, all 16 requests failed.

Following the database restart, both endpoints recovered
automatically, with an overall observed recovery time of
4.504 seconds.

The recovery-phase P95 response time returned to 18 ms,
which is close to the normal-phase value of 19 ms.

The experiment validates the initial fault injection methodology
and provides a foundation for the final comparative evaluation
of fault isolation under Research Question 4.

