import http from 'k6/http';
import { check, sleep } from 'k6';

/**
 * SecurePay Integrity Lab — k6 Performance & Concurrency Benchmark
 * Stages: 50 VUs -> 100 VUs -> 200 VUs (target concurrency)
 * Acceptance Thresholds (defined prior to execution):
 *   - P95 HTTP duration < 500ms
 *   - P99 HTTP duration < 1000ms
 *   - HTTP error rate < 1%
 */
export const options = {
  insecureSkipTLSVerify: __ENV.ALLOW_LOCAL_SELF_SIGNED === 'true',
  stages: [
    { duration: '30s', target: 50 },
    { duration: '30s', target: 100 },
    { duration: '60s', target: 200 },
    { duration: '20s', target: 0 },
  ],
  thresholds: {
    http_req_duration: ['p(95)<500', 'p(99)<1000'],
    http_req_failed: ['rate<0.01'],
  },
};

const BASE_URL = __ENV.BASE_URL || 'https://localhost';

export function setup() {
  const loginRes = http.post(
    `${BASE_URL}/api/v1/auth/login`,
    JSON.stringify({ email: 'customer@securepay.demo', password: 'Customer@12345' }),
    { headers: { 'Content-Type': 'application/json' } }
  );
  check(loginRes, { 'setup login 200': (r) => r.status === 200 });
  return { token: loginRes.json('accessToken') };
}

export default function (data) {
  const params = {
    headers: {
      Authorization: `Bearer ${data.token}`,
      'Content-Type': 'application/json',
    },
  };

  const prodRes = http.get(`${BASE_URL}/api/v1/products`, params);
  check(prodRes, { 'GET /products 200': (r) => r.status === 200 });

  const meRes = http.get(`${BASE_URL}/api/v1/auth/me`, params);
  check(meRes, { 'GET /auth/me 200': (r) => r.status === 200 });

  const ordersRes = http.get(`${BASE_URL}/api/v1/orders?page=0&size=10`, params);
  check(ordersRes, { 'GET /orders 200': (r) => r.status === 200 });

  sleep(0.5);
}
