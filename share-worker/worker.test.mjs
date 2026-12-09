import assert from "node:assert/strict";
import { createHash } from "node:crypto";
import test from "node:test";
import worker from "./worker.mjs";

const host = "https://listen.smusic-links.workers.dev";
const track = "dQw4w9WgXcQ";
const id = "1234567890abcdef12345678";
const cover = `https://i.ytimg.com/vi/${track}/hqdefault.jpg`;
const title = "<Playlist>";
const stored = { title, tracks: [track], cover: "https://example.com/art", extra: "ignored" };

function fixture(record = stored, allowPreview = false) {
  const env = {
    SHARE_CHALLENGE_SECRET: "11".repeat(32),
    CREATE_LIMIT: { limit: async ({ key }) => ({ success: key.startsWith("share:") || allowPreview }) },
    PLAYLISTS: {
      get: async key => key === id ? record : null,
      put: async () => assert.fail("Public requests must never write to KV"),
    },
  };
  return (route, init) => worker.fetch(new Request(host + route, init), env);
}

test("anonymous clients cannot create playlist links", async () => {
  const request = fixture();
  for (const route of ["/api/playlists", "/api/playlists/"]) {
    const response = await request(route, {
      method: "POST",
      headers: { "content-type": "application/json", "cf-connecting-ip": "192.0.2.1", "user-agent": "SMusic" },
      body: JSON.stringify({ title, tracks: [track] }),
    });
    assert.equal(response.status, 403);
    assert.equal(response.headers.get("cache-control"), "no-store");
  }
  assert.equal((await request("/api/playlists", { method: "PUT" })).status, 405);
  assert.equal((await request("/api/unknown")).status, 404);
});

test("existing playlist data is read-only, expiry checked and artwork derived from its first track", async () => {
  const expiresAt = Math.floor(Date.now() / 1000) + 60;
  const request = fixture({ ...stored, expiresAt });
  const response = await request(`/api/playlists/${id}`);
  assert.equal(response.headers.get("cache-control"), "no-store");
  assert.deepEqual(await response.json(), { title, tracks: [track], cover, expiresAt });
  const expired = fixture({ ...stored, expiresAt: expiresAt - 120 });
  const malformed = fixture({ ...stored, tracks: ["https://example.com/file"] });
  assert.equal((await expired(`/api/playlists/${id}`)).status, 404);
  assert.equal((await malformed(`/api/playlists/${id}`)).status, 404);
});

test("edge cache reuses share data and previews without extending their expiry", async t => {
  const now = Date.now();
  const expiresAt = Math.floor(now / 1000) + 120;
  const records = new Map();
  Object.defineProperty(globalThis, "caches", {
    configurable: true,
    value: { default: {
      match: async key => records.get(key.url)?.clone(),
      put: async (key, response) => records.set(key.url, response),
    } },
  });
  t.after(() => { delete globalThis.caches; });
  t.mock.method(Date, "now", () => now);
  const original = fixture({ ...stored, expiresAt });
  const noKvRecord = fixture(null);
  const previewPath = `/m/${id}`;
  const readPath = `/api/playlists/${id}`;
  const first = await (await original(previewPath)).text();
  assert.match(first, /Shared playlist/);
  assert.equal(await (await noKvRecord(previewPath)).text(), first);
  assert.equal((await (await noKvRecord(readPath)).json()).expiresAt, expiresAt);
  const navigation = await noKvRecord(previewPath, { headers: { "sec-fetch-mode": "navigate" } });
  assert.equal(navigation.status, 302);
  assert.equal(records.size, 2);

  Date.now.mock.mockImplementation(() => expiresAt * 1000);
  assert.equal((await original(readPath)).status, 404);
  assert.match(await (await original(previewPath)).text(), /SMusic link expired/);
});

test("stored titles and requester-supplied artwork cannot customize public previews", async () => {
  const request = fixture();
  const preview = await request(`/m/${id}?art=https://example.com/file`);
  const html = await preview.text();
  assert.ok(html.includes(cover));
  assert.ok(!html.includes("example.com"));
  assert.ok(!html.includes("&lt;Playlist&gt;"));
  const script = html.match(/<script>(.*?)<\/script>/)[1];
  const hash = createHash("sha256").update(script).digest("base64");
  assert.ok(preview.headers.get("content-security-policy").includes(`sha256-${hash}`));
});

test("catalogue metadata fetches use a fixed origin and are rate limited", async t => {
  const upstream = t.mock.method(globalThis, "fetch", async (url, options) => {
    assert.equal(url.origin, "https://www.youtube.com");
    assert.equal(url.pathname, "/oembed");
    assert.equal(options.redirect, "manual");
    return Response.json({ title: "<Catalogue playlist>", thumbnail_url: cover });
  });
  const headers = { "CF-Connecting-IP": "192.0.2.1" };
  const route = "/p/PL123456789?art=https://example.com/file";
  assert.equal((await fixture()(route, { headers })).status, 200);
  assert.equal(upstream.mock.callCount(), 0);
  const response = await fixture(stored, true)(route, { headers });
  assert.equal(upstream.mock.callCount(), 1);
  const html = await response.text();
  assert.ok(html.includes("&lt;Catalogue playlist&gt;"));
  assert.ok(html.includes(cover));
  assert.ok(!html.includes("example.com"));
});

test("Android App Links and the fixed download fallback remain available", async () => {
  const request = fixture();
  const association = await request("/.well-known/assetlinks.json");
  assert.equal((await association.json())[0].target.package_name, "com.devxrohan.smusic");
  const head = await request(`/s/${track}`, { method: "HEAD" });
  assert.equal(await head.text(), "");
  assert.equal(head.headers.get("x-content-type-options"), "nosniff");
  const redirect = await request(`/s/${track}?target=https://example.com`, {
    headers: { "sec-fetch-mode": "navigate" },
  });
  assert.equal(redirect.status, 302);
  assert.equal(redirect.headers.get("location"), "https://github.com/devxrohan/SMusic/releases/latest");
});

test("verified catalogue links resolve and derive preview art from their approved identity", async () => {
  const record = { kind: "song", id: track, expiresAt: Math.floor(Date.now() / 1000) + 60 };
  const request = fixture(record);
  assert.deepEqual(await (await request(`/api/playlists/${id}`)).json(), record);
  const preview = await request(`/m/${id}`);
  assert.ok((await preview.text()).includes(cover));
  const invalid = fixture({ ...record, id: "https://example.com/file" });
  assert.equal((await invalid(`/api/playlists/${id}`)).status, 404);
});
