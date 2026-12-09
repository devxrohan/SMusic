import { createAttestationVerifier } from "./android-attestation.mjs";
import { authorizePlaylistCreation } from "./share-authorization.mjs";
import { cleanTitle, readBody, validCatalogueShare, validPlaylist } from "./share-content.mjs";

const releases = "https://github.com/devxrohan/SMusic/releases/latest";
const shareOrigin = "https://listen.smusic-links.workers.dev";
const brand = "https://raw.githubusercontent.com/devxrohan/SMusic/main/app/src/main/res/mipmap-xxxhdpi/ic_launcher.webp";
const fingerprint = "D3:BB:66:C6:BC:D4:A6:4A:0B:0A:7D:C0:EF:4C:7F:19:E8:16:05:3F:18:D6:CF:EE:E2:F6:4C:F9:91:7E:2E:A1";
const packageName = "com.devxrohan.smusic";
const verifyAttestation = createAttestationVerifier({ packageName, signingDigest: fingerprint.replaceAll(":", "").toLowerCase() });
const videoId = /^[\w-]{11}$/;
const browseId = /^[\w-]{1,160}$/;
const shareId = /^[a-f0-9]{24}$/;
const sharePath = /^\/(s|p|a|m)\/([\w-]+)\/?$/;
const cacheMaxAge = 3600;
const youtubePlaylistId = /^(?:VL)?(?:PL|OLAK5uy_|RD|UU|LL|FL)[\w-]{6,158}$/;
const artworkPaths = new Map([
  ["i.ytimg.com", /^\/(?:vi|vi_webp)\/[\w-]{11}\/[\w-]+\.(?:jpg|webp)$/],
  ["img.youtube.com", /^\/vi\/[\w-]{11}\/[\w-]+\.jpg$/],
]);

const securityHeaders = {
  "content-security-policy": "default-src 'none'; script-src 'sha256-s1Y7sBDNg9GHSYj/hB6u3vTd/bH91YJUJI4uwOV5aZU='; base-uri 'none'; form-action 'none'; frame-ancestors 'none'",
  "x-content-type-options": "nosniff",
  "x-frame-options": "DENY",
  "referrer-policy": "no-referrer",
  "permissions-policy": "camera=(), microphone=(), geolocation=()",
};

export default {
  async fetch(request, env, ctx) {
    let response;
    try {
      response = await routeRequest(request, env, ctx);
    } catch {
      response = error("Sharing is temporarily unavailable", 503);
    }
    const headers = new Headers(response.headers);
    for (const [name, value] of Object.entries(securityHeaders)) headers.set(name, value);
    if (!headers.has("cache-control")) headers.set("cache-control", "no-store");
    return new Response(request.method === "HEAD" ? null : response.body, { status: response.status, headers });
  },
};

async function routeRequest(request, env, ctx) {
  const url = new URL(request.url);
  const path = url.pathname;
  if (request.method === "POST") {
    if (path === "/api/playlists/challenge") return authorizePlaylistCreation(request, env, true, verifyAttestation);
    if (/^\/api\/playlists\/?$/.test(path)) return authorizePlaylistCreation(request, env, false, verifyAttestation);
  }
  if (request.method !== "GET" && request.method !== "HEAD") {
    return new Response(null, { status: 405, headers: { allow: "GET, HEAD" } });
  }
  if (path === "/.well-known/assetlinks.json") {
    return Response.json([{
      relation: ["delegate_permission/common.handle_all_urls"],
      target: { namespace: "android_app", package_name: packageName, sha256_cert_fingerprints: [fingerprint] },
    }], { headers: { "cache-control": "public, max-age=3600" } });
  }
  if (path === "/api" || path.startsWith("/api/")) {
    const key = path.startsWith("/api/playlists/") ? path.slice(15) : "";
    if (!key) return error("Not found", 404);
    if (!shareId.test(key)) return error("Invalid link", 400);
    const share = await readShare(key, env, ctx);
    return share ? Response.json(share) : error("Share link unavailable", 404);
  }
  const route = sharePath.exec(path);
  if (route) {
    const [, kind, id] = route;
    if (!(kind === "s" ? videoId : kind === "m" ? shareId : browseId).test(id)) {
      return navigateToRelease();
    }
    if (isNavigation(request)) return navigateToRelease();
    const previewKey = request.method === "GET" ? edgeKey("preview", `${kind}/${id}`) : null;
    const cachedPreview = previewKey && await readEdge(previewKey);
    if (cachedPreview) {
      const headers = new Headers(cachedPreview.headers);
      headers.set("cache-control", "no-store");
      headers.delete("x-smusic-cache-until");
      return new Response(cachedPreview.body, { headers });
    }
    const share = kind === "m" ? await readShare(id, env, ctx) : null;
    const mediaKind = share?.kind || ({ s: "song", p: "playlist", a: "artist" }[kind] ?? "playlist");
    const mediaId = share?.id ?? id;
    const needsMetadata = mediaKind === "playlist" && request.method === "GET" && youtubePlaylistId.test(mediaId);
    const youtubePlaylist = needsMetadata ? await getYouTubePlaylistPreview(mediaId, request, env) : null;
    const title = kind === "m" && !share ? "SMusic link expired" : youtubePlaylist?.title ||
      ({ song: "Shared song", artist: "Shared artist", album: "Shared album" }[mediaKind] || "Shared playlist");
    const thumbnailId = mediaKind === "song" ? mediaId : share?.tracks?.[0];
    const image = youtubePlaylist?.cover || (thumbnailId ? trackCover(thumbnailId) : brand);
    const canonical = new URL(`/${kind}/${id}`, shareOrigin);
    const description = kind === "m"
      ? !share ? "Ask the sender for a new SMusic link."
        : share.expiresAt ? "Open in SMusic. The link is valid for 24 hours after sharing."
          : "Open in SMusic."
      : "Open this music in SMusic.";
    const response = preview(canonical, title, image, description);
    if (previewKey && (kind !== "m" || share?.expiresAt) && (!needsMetadata || youtubePlaylist)) {
      await writeEdge(previewKey, response, share?.expiresAt ?? Infinity, ctx);
    }
    return response;
  }
  return navigateToRelease();
}

function edgeKey(type, id) {
  return new Request(`${shareOrigin}/__cache/v1/${type}/${id}`);
}

async function readEdge(key) {
  try {
    const cached = await globalThis.caches?.default?.match(key);
    if (cached && Number(cached.headers.get("x-smusic-cache-until")) > Date.now() / 1000) return cached;
  } catch {
    // A cache failure falls through to the source data.
  }
  return null;
}

async function writeEdge(key, response, expiresAt, ctx) {
  const cache = globalThis.caches?.default;
  if (!cache) return;
  const now = Math.floor(Date.now() / 1000);
  const ttl = Math.min(cacheMaxAge, expiresAt - now);
  if (ttl <= 0) return;
  const copy = response.clone();
  const headers = new Headers(copy.headers);
  headers.set("cache-control", `public, max-age=${ttl}`);
  headers.set("x-smusic-cache-until", String(now + ttl));
  const write = cache.put(key, new Response(copy.body, { headers })).catch(() => {});
  if (ctx) ctx.waitUntil(write);
  else await write;
}

async function readShare(id, env, ctx) {
  const key = edgeKey("share", id);
  const cached = await readEdge(key);
  if (cached) return cached.json();
  const record = await env.PLAYLISTS.get(id, "json");
  if (!record) return null;
  const { title, tracks, expiresAt } = record;
  if (expiresAt != null && (!Number.isSafeInteger(expiresAt) || expiresAt <= Date.now() / 1000)) return null;
  let share;
  if (validCatalogueShare(record) && expiresAt != null) {
    share = { kind: record.kind, id: record.id, expiresAt };
  } else if (validPlaylist(record)) {
    share = { title: cleanTitle(title) || "Shared playlist", tracks, cover: trackCover(tracks[0]), expiresAt };
  } else return null;
  if (expiresAt != null) await writeEdge(key, Response.json(share), expiresAt, ctx);
  return share;
}

function trackCover(id) {
  return `https://i.ytimg.com/vi/${id}/hqdefault.jpg`;
}

function artwork(value) {
  if (typeof value !== "string" || value.length > 1200) return null;
  try {
    const url = new URL(value);
    if (url.protocol !== "https:" || url.username || url.password || url.port ||
        !artworkPaths.get(url.hostname)?.test(url.pathname)) return null;
    return `${url.origin}${url.pathname}`;
  } catch {
    return null;
  }
}

function isNavigation(request) {
  return request.headers.get("sec-fetch-mode") === "navigate" ||
    request.headers.get("sec-fetch-dest") === "document";
}

function navigateToRelease() {
  return new Response(null, {
    status: 302,
    headers: { location: releases, "cache-control": "no-store", vary: "Sec-Fetch-Mode, Sec-Fetch-Dest" },
  });
}

async function getYouTubePlaylistPreview(id, request, env) {
  const playlist = new URL("https://www.youtube.com/playlist");
  playlist.searchParams.set("list", id.replace(/^VL(?=PL|OLAK|RD|UU)/, ""));
  const metadata = new URL("https://www.youtube.com/oembed");
  metadata.searchParams.set("url", playlist.href);
  metadata.searchParams.set("format", "json");
  try {
    const ip = request.headers.get("CF-Connecting-IP");
    if (!ip || !(await env.CREATE_LIMIT?.limit({ key: `preview:${ip}` }))?.success) return null;
    const response = await fetch(metadata, {
      signal: AbortSignal.timeout(1800),
      redirect: "manual",
      cf: { cacheEverything: true, cacheTtlByStatus: { "200": 3600, "400-499": 300 } },
    });
    if (!response.ok) return null;
    const data = JSON.parse(await readBody(response));
    return {
      title: typeof data.title === "string" ? cleanTitle(data.title.slice(0, 160)) : null,
      cover: artwork(data.thumbnail_url),
    };
  } catch {
    return null;
  }
}

function preview(url, name, image, description) {
  const title = escapeHtml(name + " · SMusic");
  const picture = escapeHtml(image);
  const address = escapeHtml(url.href);
  const html = `<!doctype html><html lang="en"><head><meta charset="utf-8"><title>${title}</title>
<meta property="og:type" content="website"><meta property="og:site_name" content="SMusic">
<meta property="og:title" content="${title}"><meta property="og:description" content="${escapeHtml(description)}">
<meta property="og:image" content="${picture}"><meta property="og:url" content="${address}">
<meta name="robots" content="noindex">
</head><body><script>location.replace(${JSON.stringify(releases)});</script><a href="${releases}">Download SMusic</a></body></html>`;
  return new Response(html, { headers: {
    "content-type": "text/html; charset=utf-8", "cache-control": "no-store", "vary": "Sec-Fetch-Mode, Sec-Fetch-Dest",
  } });
}

function escapeHtml(text) {
  return text.replace(/[&<>"']/g, char => ({ "&": "&amp;", "<": "&lt;", ">": "&gt;", '"': "&quot;", "'": "&#39;" }[char]));
}

function error(message, status) {
  return Response.json({ error: message }, { status });
}
