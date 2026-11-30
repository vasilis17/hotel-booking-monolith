# Monolithic SonarQube Smoke Test

## Purpose

This initial analysis verifies that SonarQube can analyze the monolithic backend and collect maintainability metrics for RQ2.

## Environment

- Analysis date: 2026-11-30
- Operating system: Windows 11
- Architecture: Monolithic
- Spring Boot: 4.1.1
- Java: 17.0.2
- Maven: 3.10.0
- PostgreSQL: 15.20
- SonarQube Community Build: 26.11.0.134175
- Sonar Maven Scanner: 5.9.0.7382
- Scanner Java: 21.0.13
- Quality Profile: Sonar way core
- Analysis Mode: MQR
- Project Key: hotel-booking-monolith
- Project Version: 0.0.1-SNAPSHOT
- Git Commit: b78a0f807736fa4a2ea57eacdd8611c206c38447

## Prerequisites

- PostgreSQL container running
- SonarQube container running
- JAVA_HOME configured
- DB_PASSWORD environment variable configured
- JWT_SECRET environment variable configured
- SONAR_TOKEN environment variable configured

## Execution

Run the following command from the monolith directory:

    .\mvnw.cmd clean verify org.sonarsource.scanner.maven:sonar-maven-plugin:5.9.0.7382:sonar "-Dsonar.projectKey=hotel-booking-monolith" "-Dsonar.projectName=Hotel Booking - Monolithic" "-Dsonar.host.url=http://localhost:9000"

## Results

- Build: SUCCESS
- Analysis: SUCCESSFUL
- Quality Gate: Passed
- Tests: 4 passed, 0 failed
- Indexed Files: 31
- Lines of Code: 1194
- Cyclomatic Complexity: 143
- Cognitive Complexity: 82
- Technical Debt: 0 minutes
- Technical Debt Ratio: 0.0%
- Maintainability Rating: A
- Reliability Rating: C
- Security Rating: D
- Duplications: 0.0%
- Open Issues: 5
- High Severity Issues: 2
- Medium Severity Issues: 3
- Total Remediation Effort: 280 minutes
- Analysis Time: 15.961 seconds

## Identified Issues

| File | Issue | Severity |
| --- | --- | --- |
| SecurityConfig.java | CSRF protection disabled | High |
| RoomController.java | Persistent entity instead of DTO | High |
| SecurityConfig.java | CORS configuration | Medium |
| BookingService.java | Time zone-aware duration | Medium |
| UserService.java | Regular expression performance | Medium |

## Limitations

- This is a preliminary smoke test, not the final comparative experiment.
- No JaCoCo coverage report was imported.
- SonarQube uses an embedded database for evaluation purposes.
- Identified issues require further source code inspection.
- Technical debt values depend on the active quality profile.
- Complexity per KLOC values are calculated supplementary metrics.
- The analysis covers the backend, not the shared frontend.

## Results File

[SonarQube Smoke Test Results](../../../results/smoke_tests/monolithic/sonarqube/monolithic_sonarqube_smoke_test_results.csv)
