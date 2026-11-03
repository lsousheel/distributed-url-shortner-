// Use only against an isolated local database. RATE_LIMIT must accommodate this seed.
import { writeFile } from "node:fs/promises";
const base = process.env.BASE_URL || "http://localhost:8080";
if (!["localhost", "127.0.0.1"].includes(new URL(base).hostname))
  throw Error("Seeding is restricted to local services.");
const codes = [];
for (let i = 0; i < Number(process.env.DATASET_SIZE || 100); i++) {
  const response = await fetch(`${base}/api/urls`, {
    method: "POST",
    headers: { "Content-Type": "application/json" },
    body: JSON.stringify({
      destinationUrl: `https://example.com/benchmark/${i}`,
    }),
  });
  if (response.status !== 201)
    throw Error(`Seed stopped at ${i}: HTTP ${response.status}`);
  codes.push((await response.json()).code);
}
await writeFile(
  new URL("./codes.json", import.meta.url),
  JSON.stringify(codes),
);
console.log(`Seeded ${codes.length} links.`);
