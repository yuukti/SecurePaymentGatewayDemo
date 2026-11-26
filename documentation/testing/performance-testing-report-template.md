# Performance Testing Report Template (50 / 100 / 200 Concurrent Users)
## SecurePay Integrity Lab

> **Verification Policy**: Do NOT claim 200-user performance acceptance until `k6` has been executed against the target Dockerized stack and actual telemetry has been recorded below.

### 1. Pre-Defined Acceptance Thresholds
- **Target Concurrency**: 50 VUs -> 100 VUs -> 200 VUs (`automation/load-tests/k6-load-test.js`)
- **P95 Response Time**: `< 500 ms`
- **P99 Response Time**: `< 1000 ms`
- **HTTP Error Rate**: `< 1.0%`
- **Database Pool Health**: HikariCP active connections `<= 25` (`maximum-pool-size: 25`), zero connection timeouts

### 2. Execution Command
```bash
k6 run -e BASE_URL=https://localhost -e ALLOW_LOCAL_SELF_SIGNED=true \
  --summary-export=automation/load-tests/k6-summary.json \
  automation/load-tests/k6-load-test.js
```

### 3. Execution Results Table (Fill After Live Run)
| Stage | Concurrent VUs | Avg Latency (ms) | P95 Latency (ms) | P99 Latency (ms) | Throughput (req/s) | Error Rate (%) | Backend CPU / Mem | PG Pool Utilization | Pass / Fail |
| :--- | :---: | :---: | :---: | :---: | :---: | :---: | :---: | :---: | :---: |
| Stage 1 | 50 | _Pending live Docker run_ | — | — | — | — | — | — | PENDING |
| Stage 2 | 100 | _Pending live Docker run_ | — | — | — | — | — | — | PENDING |
| Stage 3 | 200 | _Pending live Docker run_ | — | — | — | — | — | — | PENDING |

### 4. Tuning Notes
- PostgreSQL 17 indexes created on `orders(customer_id, created_at DESC)`, `payments(customer_id, status)`, `security_events(event_type, created_at DESC)`, `login_attempts(email, created_at DESC)`.
- API pagination enforced (`maxSize = 100`) on all ledger/audit endpoints.
- Nginx `keepalive 32` upstream pooling and static asset `Cache-Control: public, immutable` enabled.
