import assert from "node:assert/strict";
import { createHash, createHmac } from "node:crypto";
import test from "node:test";
import { authorizePlaylistCreation } from "./share-authorization.mjs";

const secret = "11".repeat(32);
const payload = JSON.stringify({ title: "Playlist", tracks: ["dQw4w9WgXcQ"] });
const sha256 = value => createHash("sha256").update(value).digest("hex");

function fixture(acceptProof = true) {
  const records = new Map();
  let checked = 0;
  const env = {
    SHARE_CHALLENGE_SECRET: secret,
    CREATE_LIMIT: { limit: async () => ({ success: true }) },
    PLAYLISTS: {
      get: async id => records.get(id)?.data ?? null,
      put: async (id, data, options) => records.set(id, { data: JSON.parse(data), options }),
    },
  };
  const post = (body, issue = false, origin) => authorizePlaylistCreation(new Request("https://example.com", {
    method: "POST",
    body: JSON.stringify(body),
    headers: { "content-type": "application/json", "cf-connecting-ip": "192.0.2.1", ...(origin && { origin }) },
  }), env, issue, async ({ chain, signature, challenge, message }) => {
    checked++;
    assert.deepEqual(chain, ["first", "second"]);
    assert.equal(signature, "test");
    const token = new TextDecoder().decode(message).split("\n")[1];
    assert.equal(Buffer.from(challenge).toString("hex"), sha256("SMusic playlist attestation v1\n" + token));
    return acceptProof;
  });
  const challenge = async (value = payload) => (await (await post({ digest: sha256(value) }, true)).json()).token;
  return { records, post, challenge, env, checked: () => checked };
}

function proof(token) {
  return { token, payload, chain: ["first", "second"], signature: "test" };
}

test("verified requests create 24-hour records and identical retries cannot generate new links", async () => {
  const { records, post, challenge } = fixture();
  const token = await challenge();
  const response = await post(proof(token));
  assert.equal(response.status, 201);
  const created = await response.json();
  assert.equal(created.expiresAt, Number(token.split(".")[0]) + 86400);
  assert.deepEqual(await (await post(proof(token))).json(), created);
  assert.equal(records.size, 1);
  assert.deepEqual(records.get(created.id), {
    data: { ...JSON.parse(payload), expiresAt: created.expiresAt },
    options: { expiration: created.expiresAt },
  });
});

test("new proofs for the same item reuse its link without extending the expiry", async () => {
  const { records, post, challenge } = fixture();
  const firstToken = await challenge();
  const secondToken = await challenge();
  assert.notEqual(firstToken, secondToken);
  const first = await (await post(proof(firstToken))).json();
  const second = await (await post(proof(secondToken))).json();
  assert.deepEqual(second, first);
  assert.equal(records.size, 1);
  const song = JSON.stringify({ kind: "song", id: "dQw4w9WgXcQ" });
  const originalSong = await (await post({ ...proof(await challenge(song)), payload: song })).json();
  const resharedSong = await (await post({ ...proof(await challenge(song)), payload: song })).json();
  assert.deepEqual(resharedSong, originalSong);
  assert.notEqual(originalSong.id, first.id);
  assert.equal(records.size, 2);
});

test("cache reuse works across UTC boundaries and expired links get a fresh ID", async t => {
  const midnight = Date.UTC(2026, 11, 10);
  t.mock.method(Date, "now", () => midnight - 60_000);
  const { records, post, challenge } = fixture();
  const first = await (await post(proof(await challenge()))).json();
  Date.now.mock.mockImplementation(() => midnight + 60_000);
  assert.deepEqual(await (await post(proof(await challenge()))).json(), first);
  Date.now.mock.mockImplementation(() => midnight + 86_400_000);
  const next = await (await post(proof(await challenge()))).json();
  assert.notEqual(next.id, first.id);
  assert.equal(next.expiresAt, Date.now() / 1000 + 86400);
  assert.equal(records.size, 2);
});

test("browser origins, tampered payloads, or expired challenges fail before expensive verification", async () => {
  const { records, post, challenge, checked } = fixture();
  const token = await challenge();
  assert.equal((await post(proof(token), false, "https://example.com")).status, 403);
  assert.equal((await post({ ...proof(token), payload: payload + " " })).status, 403);
  const expired = [Math.floor(Date.now() / 1000) - 121, "22".repeat(16), sha256(payload)].join(".");
  const mac = createHmac("sha256", Buffer.from(secret, "hex")).update(expired).digest("hex");
  assert.equal((await post(proof(expired + "." + mac))).status, 403);
  assert.equal(checked(), 0);
  assert.equal(records.size, 0);
});

test("missing configuration, rate denial, and failed app verification never write to KV", async () => {
  const { records, env, post, challenge, checked } = fixture(false);
  const token = await challenge();
  assert.equal((await post(proof(token))).status, 403);
  assert.equal(checked(), 1);
  env.CREATE_LIMIT.limit = async () => ({ success: false });
  for (const [body, issue] of [[proof(token), false], [{ digest: sha256(payload) }, true]]) {
    const response = await post(body, issue);
    assert.equal(response.status, 429);
    assert.equal(response.headers.get("Retry-After"), "60");
  }
  assert.equal(checked(), 1);
  delete env.SHARE_CHALLENGE_SECRET;
  assert.equal((await post(proof(token))).status, 503);
  assert.equal(records.size, 0);
});

test("all online catalogue shares require attestation and accept only provider IDs", async () => {
  const { post, challenge, records } = fixture();
  const references = [
    { kind: "song", id: "dQw4w9WgXcQ" },
    { kind: "playlist", id: "VLPL12345678" },
    { kind: "artist", id: "UC" + "a".repeat(22) },
    { kind: "album", id: "MPREb12345678" },
  ];
  for (const reference of references) {
    const value = JSON.stringify(reference);
    assert.equal((await post(reference)).status, 403);
    const token = await challenge(value);
    const created = await post({ ...proof(token), payload: value });
    assert.equal(created.status, 201);
    const { id, expiresAt } = await created.json();
    assert.deepEqual(records.get(id).data, { ...reference, expiresAt });
  }
  const rejected = JSON.stringify({ kind: "song", id: "https://example.com/file" });
  assert.equal((await post({ ...proof(await challenge(rejected)), payload: rejected })).status, 400);
  assert.equal(records.size, references.length);
});
