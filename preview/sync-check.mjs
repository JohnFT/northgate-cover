// End-to-end check of the two-way sync between the current backend (8080) and
// the simple backend (8081) in the preview stack. No credentials are printed.
import { readFileSync } from "node:fs";
import { parseEnv } from "node:util";
import { randomUUID } from "node:crypto";

const { PREVIEW_PASSWORD: password } = parseEnv(
  readFileSync(new URL("../secrets/preview/.env", import.meta.url), "utf8"),
);
const TIMEOUT_MS = 30_000;
// Coverage starts today so the policies are active and can be endorsed.
const startDate = new Date().toISOString().slice(0, 10);
const endorseDate = new Date(Date.now() + 30 * 86_400_000).toISOString().slice(0, 10);
let failures = 0;

function backend(name, base) {
  const cookies = new Map();
  let token;
  async function call(method, path, body, { allow404 = false } = {}) {
    const headers = {
      "Content-Type": "application/json",
      "X-Correlation-ID": randomUUID(),
      cookie: Array.from(cookies, ([k, v]) => k + "=" + v).join("; "),
      "X-XSRF-TOKEN": decodeURIComponent(cookies.get("XSRF-TOKEN") || ""),
    };
    if (token) headers.authorization = "Bearer " + token;
    if (method === "POST") headers["Idempotency-Key"] = randomUUID();
    const response = await fetch(base + "/api/v1" + path, {
      method,
      headers,
      body: body ? JSON.stringify(body) : undefined,
    });
    for (const cookie of response.headers.getSetCookie()) {
      const pair = cookie.split(";")[0];
      const i = pair.indexOf("=");
      cookies.set(pair.slice(0, i), pair.slice(i + 1));
    }
    if (allow404 && response.status === 404) return null;
    const text = await response.text();
    if (!response.ok) {
      throw new Error(`${name} ${method} ${path} → ${response.status} ${text.slice(0, 300)}`);
    }
    return text ? JSON.parse(text) : null;
  }
  return {
    name,
    call,
    async login() {
      await call("GET", "/auth/csrf");
      token = (await call("POST", "/auth/login", { username: "admin", password })).accessToken;
    },
    async issuePolicy(label) {
      const quote = await call("POST", "/quotes", {
        businessName: `Sync ${label} ${Date.now()}`,
        businessIdType: "VAT",
        businessIdNumber: "ES" + Math.floor(Math.random() * 1e8),
        businessType: "OFFICE",
        insuredValue: 100000,
        currency: "EUR",
        startDate,
        reason: "Preview sync check",
      });
      const policy = await call("POST", `/quotes/${quote.quoteId}/issue`, { reason: "Preview sync check" });
      return { quoteId: quote.quoteId, policyId: policy.policyId };
    },
    async policy(id) {
      return call("GET", `/policies/${id}`, null, { allow404: true });
    },
  };
}

async function waitFor(description, probe) {
  const deadline = Date.now() + TIMEOUT_MS;
  let last;
  while (Date.now() < deadline) {
    try {
      last = await probe();
      if (last) return last;
    } catch (e) {
      last = e.message;
    }
    await new Promise((r) => setTimeout(r, 500));
  }
  throw new Error(`timeout: ${description}${typeof last === "string" ? " (" + last + ")" : ""}`);
}

async function step(title, fn) {
  try {
    await fn();
    console.log("PASS", title);
  } catch (e) {
    failures++;
    console.log("FAIL", title, "—", e.message);
  }
}

const current = backend("current", "http://127.0.0.1:8080");
const simple = backend("simple", "http://127.0.0.1:8081");
await step("login on both backends", async () => {
  await current.login();
  await simple.login();
});

let fromCurrent;
await step("policy issued in current appears in simple", async () => {
  fromCurrent = await current.issuePolicy("current");
  const source = await waitFor("current read model", () => current.policy(fromCurrent.policyId));
  const copy = await waitFor("policy in simple", () => simple.policy(fromCurrent.policyId));
  if (copy.summary.policyNumber !== source.summary.policyNumber) {
    throw new Error(`policy number ${copy.summary.policyNumber} ≠ ${source.summary.policyNumber}`);
  }
});

let fromSimple;
await step("policy issued in simple appears in current", async () => {
  fromSimple = await simple.issuePolicy("simple");
  const source = await simple.policy(fromSimple.policyId);
  const copy = await waitFor("policy in current", () => current.policy(fromSimple.policyId));
  if (copy.summary.policyNumber !== source.summary.policyNumber) {
    throw new Error(`policy number ${copy.summary.policyNumber} ≠ ${source.summary.policyNumber}`);
  }
});

await step("endorsement in simple of a current policy reaches current", async () => {
  if (!fromCurrent) throw new Error("skipped: no policy from current");
  await simple.call("POST", `/policies/${fromCurrent.policyId}/endorsements`, {
    effectiveDate: endorseDate,
    insuredValue: 150000,
    reason: "Preview sync check",
  });
  await waitFor("endorsement in current", async () => {
    const p = await current.policy(fromCurrent.policyId);
    return p && p.summary.latestVersionNumber === 2 ? p : null;
  });
});

await step("endorsement in current of a simple policy reaches simple", async () => {
  if (!fromSimple) throw new Error("skipped: no policy from simple");
  await current.call("POST", `/policies/${fromSimple.policyId}/endorsements`, {
    effectiveDate: endorseDate,
    insuredValue: 150000,
    reason: "Preview sync check",
  });
  await waitFor("endorsement in simple", async () => {
    const p = await simple.policy(fromSimple.policyId);
    return p && p.summary.latestVersionNumber === 2 ? p : null;
  });
});

console.log(failures ? `${failures} check(s) failed` : "Sync OK in both directions");
process.exit(failures ? 1 : 0);
