import http from 'k6/http';
import { check } from 'k6';
import exec from 'k6/execution';
import { Counter } from 'k6/metrics';

const API = 'http://host.docker.internal:8080/api';
const USERS = 100;
const results = new Counter('payment_results');
export const options = {
  setupTimeout: '3m',
  scenarios: { pay: { executor: 'shared-iterations', vus: 10, iterations: 700, maxDuration: '5m' } },
  thresholds: {
    checks: ['rate>0.99'],
    'http_req_duration{name:pay}': ['p(95)<1000'],
    'payment_results{status:COMPLETED}': ['count>0'],
    'payment_results{status:PENDING_REVIEW}': ['count>=0'],
    'payment_results{status:BLOCKED}': ['count>=0'],
  },
};
function post(path, body, headers = {}, name = 'setup') {
  return http.post(API + path, JSON.stringify(body),
    { headers: { 'Content-Type': 'application/json', ...headers }, tags: { name } });
}
export function setup() {
  const run = Date.now() % 100000000;
  const users = [];
  for (let i = 0; i < USERS; i++) {
    const login = { username: `load${run}_${i}`, password: 'demo-password-1' };
    post('/auth/register', login);
    const token = post('/auth/login', login).json('access_token');
    post('/wallet/demo-funds', { amount: 1000 }, { Authorization: `Bearer ${token}` });
    users.push({ name: login.username, token });
  }
  return users;
}
export default function (users) {
  const n = exec.scenario.iterationInTest;
  const payer = users[n % USERS];
  const res = post('/payments', { payee: users[(n + 1) % USERS].name, amount: 10 },
    { Authorization: `Bearer ${payer.token}`, 'Idempotency-Key': `k${n}`, 'X-Device-Id': 'load' }, 'pay');
  check(res, { 'status 200': r => r.status === 200 });
  if (res.status === 200) results.add(1, { status: res.json('status') });
}
