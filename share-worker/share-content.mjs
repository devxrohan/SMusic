const videoId = /^[A-Za-z0-9_-]{11}$/;
const catalogueIds = new Map([
  ["song", videoId],
  ["playlist", /^(?:VL)?(?:PL|OLAK5uy_|RD|UU|LL|FL)[A-Za-z0-9_-]{6,150}$/],
  ["artist", /^UC[A-Za-z0-9_-]{22}$/],
  ["album", /^(?:MPREb|OLAK5uy_)[A-Za-z0-9_-]{3,150}$/],
]);

export function validCatalogueShare(value) {
  return value && typeof value.id === "string" && catalogueIds.get(value.kind)?.test(value.id);
}

export function hex(bytes) {
  return Array.from(new Uint8Array(bytes), byte => byte.toString(16).padStart(2, "0")).join("");
}

export function fromHex(value) {
  return Uint8Array.from(value.match(/../g), byte => Number.parseInt(byte, 16));
}

export function validPlaylist(value) {
  return value && typeof value === "object" && !Array.isArray(value) &&
    typeof value.title === "string" && value.title.length <= 160 &&
    Array.isArray(value.tracks) && value.tracks.length >= 1 && value.tracks.length <= 250 &&
    value.tracks.every(id => typeof id === "string" && videoId.test(id));
}

export function cleanTitle(value) {
  return value.replace(/[\p{Cc}\u202A-\u202E\u2066-\u2069]/gu, "").trim();
}

export async function readBody(response, maxBytes = 8192) {
  const reader = response.body?.getReader();
  if (!reader) throw new Error("Missing body");
  const decoder = new TextDecoder("utf-8", { fatal: true });
  let length = 0;
  let text = "";
  try {
    while (true) {
      const { value, done } = await reader.read();
      if (done) return text + decoder.decode();
      if ((length += value.byteLength) > maxBytes) throw new Error("Payload too large");
      text += decoder.decode(value, { stream: true });
    }
  } catch (error) {
    await reader.cancel().catch(() => {});
    throw error;
  } finally {
    reader.releaseLock();
  }
}
