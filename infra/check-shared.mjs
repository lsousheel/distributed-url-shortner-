// Run against two locally running app instances with the same rate limit and secret.
// Use the same numeric host so IPv4/IPv6 loopback identities do not split the quota.
const bases = ['http://127.0.0.1:8080', 'http://127.0.0.1:8081'];
const statuses = [];
for (let i = 0; i < 21; i++) {
  const response = await fetch(`${bases[i % 2]}/api/urls`, {
    method: 'POST', headers: {'Content-Type':'application/json'},
    body: JSON.stringify({destinationUrl:'https://example.com/shared-rate-check'}),
  });
  statuses.push(response.status);
  if (![201,429].includes(response.status)) throw Error(`Unexpected HTTP ${response.status}`);
}
if (!statuses.includes(429)) throw Error('Expected shared default quota of 20 to reject at least one request.');
console.log(JSON.stringify({requests:statuses.length,created:statuses.filter(s=>s===201).length,limited:statuses.filter(s=>s===429).length}));
