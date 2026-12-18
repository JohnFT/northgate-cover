// Smoke test for the isolated Compose stack. No credentials or cookies are printed.
import { readFileSync } from "node:fs";
import { parseEnv } from "node:util";
import assert from "node:assert/strict";

const origin = "http://127.0.0.1:4201";
const { PREVIEW_PASSWORD: password } = parseEnv(
  readFileSync(new URL("../secrets/preview/.env", import.meta.url), "utf8"),
);
const cookies = new Map();
async function request(path, body) {
  const headers = {
    origin,
    cookie: Array.from(cookies, ([key, value]) => key + "=" + value).join("; "),
    "X-XSRF-TOKEN": decodeURIComponent(cookies.get("XSRF-TOKEN") || ""),
    "Content-Type": "application/json",
  };
  const response = await fetch(origin + path, {
    method: body ? "POST" : "GET",
    headers,
    redirect: "manual",
    body: JSON.stringify(body),
  });
  for (const cookie of response.headers.getSetCookie()) {
    const pair = cookie.split(";")[0];
    const index = pair.indexOf("=");
    cookies.set(pair.slice(0, index), pair.slice(index + 1));
  }
  console.log(path, response.status);
  assert(response.ok, path + " failed");
  return response.text();
}
// Spanish is the default; the checks below read the English texts
assert((await request("/login")).includes("Bienvenido de nuevo"));
cookies.set("ng-locale", "en");
assert((await request("/login")).includes("Welcome back"));
await request("/api/auth/csrf");
await request("/api/auth/login", { username: "admin", password });
try {
  await request("/api/auth/session");
  await request("/api/quotes?size=10");
  for (const theme of ["light", "dark"]) {
    cookies.set("ng-theme", theme);
    const html = await request("/");
    assert(html.includes('data-theme="' + theme + '"'));
    assert(
      html.includes("Requires attention") && html.includes("Recent policies"),
    );
    assert(!html.includes(">Unavailable<") && !html.includes('role="alert"'));
  }
  for (const path of [
    "/quotes",
    "/quotes?readyToIssue=true",
    "/quotes/new",
    "/policies?status=ACTIVE",
    "/policies?status=CANCELLATION_SCHEDULED",
    "/risk-review",
    "/admin/users/new",
    "/admin/markets",
  ]) {
    const html = await request(path);
    assert.match(html, /<h1/);
    // The texts travel with the page (TanStack state): look for a rendered alert
    assert(!html.includes('role="alert"'), path + " shows an error");
  }
} finally {
  await request("/api/auth/logout", {});
}
