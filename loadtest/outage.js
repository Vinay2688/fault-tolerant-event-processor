import http from 'k6/http';
import { check } from 'k6';
import { Counter } from 'k6/metrics';

const BASE = __ENV.BASE_URL || 'http://localhost:8080';
const accepted = new Counter('orders_accepted');
const failed = new Counter('orders_failed');
const buffered = new Counter('orders_buffered');

export const options = {
  scenarios: {
    steady: {
      executor: 'constant-arrival-rate',
      rate: 20,
      timeUnit: '1s',
      duration: '60s',      // 20 orders/s for 60 s = about 1200 orders
      preAllocatedVUs: 50,
      maxVUs: 150,
    },
  },
};

export default function () {
 
  const id = `ob-${__VU}-${__ITER}-${Date.now()}`;
  const body = JSON.stringify({ eventId: id, type: 'ORDER_PLACED', payload: '{"n":1}' });

  const res = http.post(`${BASE}/events`, body, {
    headers: { 'Content-Type': 'application/json', 'X-Client-Id': `client-${__VU}-${__ITER}` },
    timeout: '5s',
  });

  if (res.status === 201) { accepted.add(1); }
  else if (res.status === 202) { buffered.add(1); }
  else { failed.add(1); }
  check(res, { 'status is 201 or 202': (r) => r.status === 201 || r.status === 202 });
}