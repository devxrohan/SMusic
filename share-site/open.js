"use strict";

const params = new URLSearchParams(location.search);
const types = ["song", "playlist", "artist", "mix"].filter(type => params.has(type));
const type = types.length === 1 ? types[0] : null;
const values = type ? params.getAll(type) : [];
const pattern = type === "song" ? /^[A-Za-z0-9_-]{11}$/ : /^[A-Za-z0-9_-]{1,160}$/;
const open = document.getElementById("open");
const release = document.getElementById("download").href;
const names = params.getAll("name");
const snapshot = type === "mix";
const valid = snapshot
  ? values.length === 1 && /^(?:[A-Za-z0-9_-]{11}){1,250}$/.test(values[0]) &&
    names.length === 1 && /^[A-Za-z0-9_-]{0,288}$/.test(names[0]) &&
    Array.from(params.keys()).length === 2
  : values.length === 1 && pattern.test(values[0]);

if (valid) {
  const title = snapshot ? "&name=" + encodeURIComponent(names[0]) : "";
  const route = `open?${type}=${encodeURIComponent(values[0])}${title}`;
  open.href = /Android.*Chrome\//.test(navigator.userAgent)
    ? `intent://${route}#Intent;scheme=smusic;S.browser_fallback_url=${encodeURIComponent(release)};end`
    : `smusic://${route}`;
  open.hidden = false;
  document.getElementById("heading").textContent = `Open this ${snapshot ? "playlist" : type}`;
  document.getElementById("message").textContent =
    "If your chat browser blocks opening apps, open this page in your phone’s browser. Need the app? Get the latest APK from GitHub.";
} else {
  document.getElementById("heading").textContent = "This link is incomplete";
  document.getElementById("message").textContent = "Ask the sender to share the item again from SMusic.";
}
