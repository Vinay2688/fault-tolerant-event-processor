import http from 'k6/http';
import { check } from 'k6';

const BASE = __ENV.BASE_URL || 'http://localhost:8080';

export const options = {
  scenarios: {
    rush: {
      executor: 'constant-arrival-rate',
      rate: 50,            // 50 new orders every second...
      timeUnit: '1s',
      duration: '30s',     // ...for 30 seconds = about 1500 orders
      preAllocatedVUs: 50,
      maxVUs: 200,
    },
  },
  thresholds: {
    http_req_failed: ['rate<0.01'],      // fewer than 1% errors
    http_req_duration: ['p(95)<500'],    // 95% answered in under 500 ms
  },
};

export default function () {
  const id = `lt-${__VU}-${__ITER}-${Date.now()}`;
  const body = JSON.stringify({ eventId: id, type: 'ORDER_PLACED', payload: '{"n":1}' });

  const res = http.post(`${BASE}/events`, body, {
    headers: {
      'Content-Type': 'application/json',
      // every order comes from a different customer, so the rate limiter
      // (5 per 10s per client) doesn't block our own test
      'X-Client-Id': `client-${__VU}-${__ITER}`,
    },
  });

  check(res, { 'status is 201': (r) => r.status === 201 });
}