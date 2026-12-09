import { cleanTitle, fromHex, hex, readBody, validCatalogueShare, validPlaylist } from "./share-content.mjs";

const encoder = new TextEncoder();
const challengeLifetime = 120;
const playlistLifetime = 86400;
const retryAfterSeconds = "60";
const attestationContext = "SMusic playlist attestation v1\n";
const signatureContext = "SMusic playlist signature v1\n";
const digestPattern = /^[a-f0-9]{64}$/;
const tokenPattern = /^(\d{10})\.([a-f0-9]{32})\.([a-f0-9]{64})\.([a-f0-9]{64})$/;
const digest = text => crypto.subtle.digest("SHA-256", encoder.encode(text));
const seconds = () => Math.floor(Date.now() / 1000);

function error(message, status) {
  return Response.json({ error: message }, { status });
}

async function storeShare(kv, key, content, issuedAt, now) {
  const normalized = JSON.stringify(content);
  const window = Math.floor(issuedAt / playlistLifetime);
  const ids = await Promise.all([window, window - 1].map(async period => {
    const input = encoder.encode(`SMusic share cache v1\n${period}\n${normalized}`);
    return hex(await crypto.subtle.sign("HMAC", key, input)).slice(0, 24);
  }));
  for (const id of ids) {
    const record = await kv.get(id, "json");
    if (!record || !Number.isSafeInteger(record.expiresAt) || record.expiresAt <= now) continue;
    const { expiresAt, ...storedContent } = record;
    if (JSON.stringify(storedContent) !== normalized) return error("Could not create this link", 409);
    return Response.json({ id, expiresAt }, { status: 201 });
  }
  const id = ids[0];
  const expiresAt = issuedAt + playlistLifetime;
  await kv.put(id, JSON.stringify({ ...content, expiresAt }), { expiration: expiresAt });
  return Response.json({ id, expiresAt }, { status: 201 });
}

async function requestBody(request, maxBytes) {
  const type = request.headers.get("content-type")?.split(";", 1)[0].trim().toLowerCase();
  const encoding = request.headers.get("content-encoding")?.trim().toLowerCase();
  if (type !== "application/json" || (encoding && encoding !== "identity")) return null;
  if (Number(request.headers.get("content-length")) > maxBytes) return null;
  try {
    const data = JSON.parse(await readBody(request, maxBytes));
    return data && typeof data === "object" && !Array.isArray(data) ? data : null;
  } catch {
    return null;
  }
}

export async function authorizePlaylistCreation(request, env, issueToken, verifyAttestation) {
  if (!digestPattern.test(env.SHARE_CHALLENGE_SECRET ?? "") || !env.CREATE_LIMIT) {
    return error("Online playlist link creation is unavailable", 503);
  }
  if (request.headers.has("origin") || request.headers.get("sec-fetch-site") === "cross-site") {
    return error("Verified SMusic access required", 403);
  }
  const ip = request.headers.get("CF-Connecting-IP");
  if (!ip || !(await env.CREATE_LIMIT.limit({ key: `share:${ip}` })).success) {
    return Response.json({ error: "Too many share requests" }, {
      status: 429,
      headers: { "Retry-After": retryAfterSeconds, "Cache-Control": "no-store" },
    });
  }
  const data = await requestBody(request, issueToken ? 128 : 24576);
  if (!data) return error("Invalid request", 400);
  const key = await crypto.subtle.importKey(
    "raw", fromHex(env.SHARE_CHALLENGE_SECRET), { name: "HMAC", hash: "SHA-256" }, false, ["sign", "verify"],
  );
  if (issueToken) {
    if (Object.keys(data).length !== 1 || typeof data.digest !== "string" || !digestPattern.test(data.digest)) {
      return error("Invalid request", 400);
    }
    const value = `${seconds()}.${hex(crypto.getRandomValues(new Uint8Array(16)))}.${data.digest}`;
    const mac = hex(await crypto.subtle.sign("HMAC", key, encoder.encode(value)));
    return Response.json({ token: `${value}.${mac}` });
  }

  const { token, payload, chain, signature } = data;
  const parts = typeof token === "string" && token.length === 173 ? tokenPattern.exec(token) : null;
  if (!parts || Object.keys(data).length !== 4 ||
      typeof payload !== "string" || encoder.encode(payload).byteLength > 8192 ||
      !Array.isArray(chain) || chain.length < 2 || chain.length > 6 ||
      !chain.every(cert => typeof cert === "string" && cert.length <= 4800) ||
      typeof signature !== "string" || signature.length > 100) {
    return error("Verified SMusic access required", 403);
  }
  const [, issuedAt, nonce, payloadDigest, mac] = parts;
  const age = seconds() - Number(issuedAt);
  const tokenValid = age >= 0 && age <= challengeLifetime &&
    await crypto.subtle.verify("HMAC", key, fromHex(mac), encoder.encode(`${issuedAt}.${nonce}.${payloadDigest}`));
  if (!tokenValid || hex(await digest(payload)) !== payloadDigest) return error("Invalid or expired share proof", 403);

  let share;
  try {
    share = JSON.parse(payload);
  } catch {
    return error("Invalid playlist", 400);
  }
  const catalogue = validCatalogueShare(share);
  if ((!catalogue && !validPlaylist(share)) || Object.keys(share).length !== 2) {
    return error("Invalid share item", 400);
  }
  if (!await verifyAttestation({
    chain, signature,
    challenge: new Uint8Array(await digest(attestationContext + token)),
    message: encoder.encode(signatureContext + token),
  })) return error("Verified SMusic access required", 403);

  const content = catalogue
    ? { kind: share.kind, id: share.id }
    : { title: cleanTitle(share.title) || "Shared playlist", tracks: share.tracks };
  return storeShare(env.PLAYLISTS, key, content, Number(issuedAt), seconds());
}
