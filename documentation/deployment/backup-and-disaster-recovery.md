# Backup and Disaster Recovery Guide
## SecurePay Integrity Lab

### 1. Recovery Objectives
- **RPO (Recovery Point Objective)**: <= 15 minutes (via continuous WAL archiving / scheduled base backups in production).
- **RTO (Recovery Time Objective)**: <= 30 minutes for full containerized stack restoration.

### 2. Automated Logical Backup (PostgreSQL 17)
```bash
# Run from host with Docker Compose running
./docker/scripts/backup-db.sh
```
The script runs `pg_dump -Fc` inside the internal `postgres` container (without exposing port 5432), writes a timestamped custom-format dump to `./backups/`, verifies non-zero size, and computes a SHA-256 checksum.

### 3. Encrypted Off-Site Archival (Production)
In production deployments:
1. Encrypt dumps with `age` or `gpg` using a KMS-managed recipient key before uploading to S3/GCS Object Lock buckets.
2. Retain daily backups for 30 days, monthly backups for 12 months, and financial/audit archives according to statutory retention schedules (7-8 years for Indian tax/GST accounting records).

### 4. Restoration Procedure
```bash
# 1. Verify checksum
sha256sum -c backups/securepay_<timestamp>.dump.sha256

# 2. Stop backend to prevent active writes
docker compose stop backend

# 3. Restore dump into PostgreSQL 17
docker compose exec -T postgres pg_restore -U "$POSTGRES_USER" -d "$POSTGRES_DB" --clean --if-exists < backups/securepay_<timestamp>.dump

# 4. Restart backend and verify Flyway + health check
docker compose start backend
curl -k https://localhost/actuator/health
```

### 5. Key Material & Secrets Recovery
- **RSA JWT Keys**: Store private signing keys in a secret manager (HashiCorp Vault / AWS Secrets Manager / GCP Secret Manager). Rotating the RSA keypair cleanly invalidates prior tokens and forces re-authentication.
- **TLS Certificates**: Never back up local dev keys to Git; in production renew automatically via ACME/Certbot or enterprise PKI.

### 6. Quarterly DR Drill Checklist
- [ ] Restore latest dump into an isolated staging PostgreSQL 17 container.
- [ ] Verify row counts for `orders`, `payments`, `audit_events`, `security_events`, `consent_records`.
- [ ] Run `./automation/postman/run-newman.sh` smoke test against restored instance.
- [ ] Record actual RTO and checksum verification result in DR log.
