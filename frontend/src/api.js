// Thin wrapper around fetch. Throws an Error whose message comes from the
// backend's JSON error body, so the UI can show it directly.
async function request(path, options) {
  const res = await fetch(path, {
    headers: { 'Content-Type': 'application/json' },
    ...options,
  });
  if (!res.ok) {
    let message = `Request failed (${res.status})`;
    try {
      const body = await res.json();
      if (body.message) message = body.message;
    } catch {
      // body was not JSON; keep the default message
    }
    throw new Error(message);
  }
  return res.json();
}

export function createShortUrl(url, customAlias) {
  const body = { url };
  if (customAlias && customAlias.trim()) body.customAlias = customAlias.trim();
  return request('/api/urls', { method: 'POST', body: JSON.stringify(body) });
}

export function listUrls() {
  return request('/api/urls');
}
