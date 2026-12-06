// k6 load test: authenticated browsing, search, small uploads and downloads.
//   k6 run -e BASE_URL=https://files.staging.example.com -e EMAIL=... -e PASSWORD=... \
//          loadtest/upload_download.js
import http from 'k6/http';
import { check, sleep } from 'k6';
import crypto from 'k6/crypto';

const BASE = __ENV.BASE_URL || 'http://localhost:8080';

export const options = {
  scenarios: {
    browse: {
      executor: 'constant-arrival-rate',
      rate: 250, timeUnit: '1s', duration: '5m',
      preAllocatedVUs: 100, maxVUs: 400, exec: 'browse',
    },
    upload: {
      executor: 'constant-arrival-rate',
      rate: 50, timeUnit: '1s', duration: '5m',
      preAllocatedVUs: 50, maxVUs: 200, exec: 'upload',
    },
  },
  thresholds: {
    http_req_failed: ['rate<0.01'],
    'http_req_duration{kind:browse}': ['p(95)<300'],
    'http_req_duration{kind:search}': ['p(95)<300'],
  },
};

export function setup() {
  const res = http.post(`${BASE}/api/auth/login`,
    JSON.stringify({ email: __ENV.EMAIL, password: __ENV.PASSWORD }),
    { headers: { 'Content-Type': 'application/json' } });
  check(res, { 'logged in': (r) => r.status === 200 });
  return { token: res.json('accessToken') };
}

function auth(data, kind) {
  return { headers: { Authorization: `Bearer ${data.token}`, 'Content-Type': 'application/json' },
           tags: { kind } };
}

export function browse(data) {
  const root = http.get(`${BASE}/api/folders/root?size=50`, auth(data, 'browse'));
  check(root, { 'listing ok': (r) => r.status === 200 });
  const terms = ['report', 'invoice', 'design', 'q3', 'notes'];
  const q = terms[Math.floor(Math.random() * terms.length)];
  const res = http.get(`${BASE}/api/search?q=${q}&size=20`, auth(data, 'search'));
  check(res, { 'search ok': (r) => r.status === 200 });
  const hits = res.json('hits') || [];
  if (hits.length > 0) {
    const dl = http.get(`${BASE}/api/downloads/${hits[0].id}`, auth(data, 'browse'));
    check(dl, { 'download url': (r) => r.status === 200 });
  }
  sleep(0.1);
}

// Single-part upload: init, presign, PUT to storage, complete.
export function upload(data) {
  const body = `load test ${__VU}-${__ITER}-${Date.now()} ` + 'x'.repeat(2048);
  const sha = crypto.sha256(body, 'hex');
  const init = http.post(`${BASE}/api/uploads`, JSON.stringify({
    fileName: `lt-${__VU}-${__ITER}.txt`, contentType: 'text/plain', size: body.length, sha256: sha,
  }), auth(data, 'upload'));
  if (!check(init, { 'init ok': (r) => r.status === 201 })) return;
  if (init.json('deduplicated')) return;

  const id = init.json('uploadId');
  const urls = http.post(`${BASE}/api/uploads/${id}/parts/urls`, JSON.stringify({ partNumbers: [1] }),
    auth(data, 'upload')).json();
  const part = urls[0];
  const headers = {};
  for (const [k, v] of Object.entries(part.headers || {})) {
    if (k.toLowerCase() !== 'host') headers[k] = v[0];
  }
  headers['x-amz-checksum-sha256'] = crypto.sha256(body, 'base64');
  const put = http.put(part.url, body, { headers, tags: { kind: 'storage' } });
  check(put, { 'part stored': (r) => r.status === 200 });
  const done = http.post(`${BASE}/api/uploads/${id}/complete`, null, auth(data, 'upload'));
  check(done, { 'completed': (r) => r.status === 200 });
}
