import assert from 'node:assert/strict';
import { execFileSync } from 'node:child_process';

// Requires the local distributed Compose profile; never targets hosted services.
const base = 'http://127.0.0.1:8080';
const docker = process.env.DOCKER_BIN || 'docker';
function compose(...args) {
  return execFileSync(docker, ['compose', '--profile', 'distributed', ...args], {
    encoding: 'utf8', stdio: ['ignore', 'pipe', 'pipe'],
  }).trim();
}
async function create(extraHeaders = {}) {
  return fetch(`${base}/api/urls`, {
    method: 'POST', headers: {'Content-Type':'application/json', ...extraHeaders},
    body: JSON.stringify({destinationUrl:'https://example.com/distributed-smoke'}),
  });
}
async function redirect(code) {
  const response = await fetch(`${base}/s/${code}`, {redirect:'manual'});
  assert.equal(response.status,302);
  assert.equal(response.headers.get('location'),'https://example.com/distributed-smoke');
  assert.equal(response.headers.get('cache-control'),'no-store');
}
const created = await create();
assert.equal(created.status,201,'Creation must succeed; wait for the previous rate window to reset before running this test.');
const {code} = await created.json();
for (const instance of ['app-a','app-b']) {
  const status = compose('exec','-T',instance,'curl','-s','-o','/dev/null','-w','%{http_code}',`http://localhost:8080/s/${code}`);
  assert.equal(status,'302',`${instance} must resolve the shared persisted mapping`);
}
const statuses = [];
for (let i=0;i<21;i++) {
  // An untrusted visitor cannot evade the edge quota by forging forwarding headers.
  statuses.push((await create({'X-Forwarded-For':`192.0.2.${i+1}`})).status);
}
assert.ok(statuses.every(status => [201,429].includes(status)));
assert.ok(statuses.includes(429),'The two backends must enforce one shared quota');
try {
  compose('stop','app-a');
  for (let i=0;i<10;i++) await redirect(code);
} finally {
  compose('up','-d','--wait','app-a');
}
await redirect(code);
console.log(JSON.stringify({
  crossInstanceRedirects:'passed',
  creations:statuses.filter(s=>s===201).length,
  limited:statuses.filter(s=>s===429).length,
  forgedForwardingHeaders:'did not bypass limit',
  redirectsWithOneInstanceStopped:10,
  recovery:'passed',
}));
