import http from 'k6/http';
import { check } from 'k6';

export const options = {
  scenarios: {
    ingest: {
      executor: 'constant-vus',
      vus: 10,
      duration: '20s',
    },
  },
  thresholds: {
    http_req_failed: ['rate<0.01'],
  },
};

const BASE = __ENV.BASE_URL || 'http://localhost:8080';
const KEY = __ENV.EXPERIMENT_KEY || 'load-checkout';

export default function () {
  const userId = `ingest-${__VU}-${__ITER}`;
  const exposure = http.post(
    `${BASE}/api/v1/events/exposures`,
    JSON.stringify({
      eventId: `exp-${userId}`,
      experimentKey: KEY,
      userId,
      variantKey: __ITER % 2 === 0 ? 'control' : 'treatment',
    }),
    { headers: { 'Content-Type': 'application/json' } },
  );
  check(exposure, { 'exposure accepted': (r) => r.status === 202 });

  if (__ITER % 5 === 0) {
    const conversion = http.post(
      `${BASE}/api/v1/events/conversions`,
      JSON.stringify({
        eventId: `conv-${userId}`,
        experimentKey: KEY,
        userId,
        metricKey: 'conversion',
      }),
      { headers: { 'Content-Type': 'application/json' } },
    );
    check(conversion, { 'conversion accepted': (r) => r.status === 202 });
  }
}
