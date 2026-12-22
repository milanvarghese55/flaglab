import http from 'k6/http';
import { check } from 'k6';

export const options = {
  scenarios: {
    evaluate: {
      executor: 'constant-vus',
      vus: 20,
      duration: '20s',
    },
  },
  thresholds: {
    http_req_failed: ['rate<0.01'],
    http_req_duration: ['p(95)<50'],
  },
};

const BASE = __ENV.BASE_URL || 'http://localhost:8080';
const KEY = __ENV.EXPERIMENT_KEY || 'load-checkout';

export default function () {
  const userId = `user-${__VU}-${__ITER}`;
  const res = http.post(
    `${BASE}/api/v1/evaluate`,
    JSON.stringify({
      experimentKey: KEY,
      userId,
      attributes: { country: 'US', plan: 'pro' },
    }),
    { headers: { 'Content-Type': 'application/json' } },
  );
  check(res, {
    'status 200': (r) => r.status === 200,
    'has variant': (r) => r.json('variant') !== undefined,
  });
}
