# Test Automation Execution Guide & WCAG 2.2 AA VPAT Summary
## SecurePay Integrity Lab

### 1. Backend JUnit 5, Mockito, Spring Security Test & REST Assured
```bash
cd backend
mvn -B test
```
- **Suites Executed**:
  - `MoneyAndJwtUnitTest` (6 unit tests: BigDecimal GST math, RS256 valid/tampered/alg-none/revoked JWT, HMAC signature verification)
  - `VulnerableLabProdGuardTest` (2 tests: startup hard-fail if `LAB_VULNERABLE_MODE=true` in `prod`)
  - `SecurityControlsMockMvcTest` (3 Spring Security MockMvc tests: unauthenticated 401, `/actuator/health`, enumeration-safe forgot password)
  - `SecurePayRestAssuredTest` (7 full-stack HTTP tests covering Admin/Customer login, RBAC, JWT tampering, mass-assignment role escalation, IDOR, amount tampering, status=SUCCESS spoof, replay idempotency, HMAC webhooks, all 8 Security Lab scenarios, DPDP consent/erasure legal hold, Swagger `/v3/api-docs`, and refresh rotation + reuse detection)
- **Reports**: `backend/target/surefire-reports/`

### 2. Frontend Unit & axe-core WCAG 2.2 AA Accessibility Tests
```bash
cd frontend
npm run typecheck
npm run test
npm run build
```

### 3. Postman / Newman 14-Folder API Suite
```bash
./automation/postman/run-newman.sh https://localhost
```

### 4. Playwright E2E + axe-core Accessibility Suite
```bash
cd automation/playwright
npm install
npx playwright install chromium
ALLOW_LOCAL_SELF_SIGNED=true BASE_URL=https://localhost npm test
```

### 5. Python Selenium Suite (Chrome & Firefox)
```bash
cd automation/selenium
python3 -m venv .venv && source .venv/bin/activate
pip install -r requirements.txt
ALLOW_LOCAL_SELF_SIGNED=true BROWSER=chrome pytest test_securepay_e2e.py --html=report-chrome.html
ALLOW_LOCAL_SELF_SIGNED=true BROWSER=firefox pytest test_securepay_e2e.py --html=report-firefox.html
```
Failure screenshots are saved automatically to `automation/selenium/screenshots/`.

### 6. WCAG 2.2 AA Accessibility Conformance (VPAT 2.5 Summary)
| Criterion | Conformance | Implementation Notes |
| :--- | :--- | :--- |
| 1.3.1 Info & Relationships (A) | Supports | Semantic `<header>`, `<nav aria-label="Primary">`, `<main>`, `<caption>`, `<th scope="col">`, explicit `<label>` associations |
| 1.4.3 Contrast (Minimum) (AA) | Supports | Primary `#0f3d6e` on `#ffffff` (>10:1), text `#0f172a` (>15:1) |
| 2.1.1 Keyboard (A) | Supports | Full keyboard navigation, skip link (`Skip to main content`), keyboard-scrollable table wrappers (`tabIndex={0}`) |
| 2.4.1 Bypass Blocks (A) | Supports | Skip link targeting `#main-heading` (`tabIndex={-1}`) |
| 2.4.2 Page Titled (A) | Supports | Dynamic unique `<title>` per route |
| 2.4.7 Focus Visible (AA) | Supports | High-contrast 3px `:focus-visible` outline with 2px offset |
| 2.5.8 Target Size (Minimum) (AA) | Supports | MUI buttons styled with `minHeight: 40px` |
| Native Modal Dialog Semantics | Supports | Native `<dialog>` via `showModal()` with `Esc` dismissal, inert backdrop, and `overscroll-behavior: contain` |
| Automated Audit | Verified | Vitest + `axe-core` executed on LoginPage: **0 critical/serious violations**; Playwright `@axe-core/playwright` included for full live E2E audit |
