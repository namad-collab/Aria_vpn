export interface Env {
  DB: D1Database;
  APP_ENV?: string;
  PORTAL_ORIGIN?: string;
}

const MAX_JSON_BYTES = 1_100_000;
const PAIR_TTL_SECONDS = 300;
const UPLOAD_TTL_SECONDS = 600;
const MAX_ATTEMPTS = 5;

const json = (data: unknown, status = 200, origin: string | null = null, allowedOrigin?: string): Response => {
  const headers = new Headers({
    "content-type": "application/json; charset=utf-8",
    "cache-control": "no-store",
    "x-content-type-options": "nosniff",
    "referrer-policy": "no-referrer",
    "access-control-allow-headers": "authorization, content-type",
    "access-control-allow-methods": "GET, POST, PUT, OPTIONS",
    "vary": "Origin",
  });
  if (origin && allowedOrigin && origin === allowedOrigin) headers.set("access-control-allow-origin", allowedOrigin);
  return new Response(JSON.stringify(data), { status, headers });
};

const randomToken = (bytes = 32): string => {
  const value = crypto.getRandomValues(new Uint8Array(bytes));
  return Array.from(value, (v) => v.toString(16).padStart(2, "0")).join("");
};

const sha256 = async (value: string): Promise<string> => {
  const digest = await crypto.subtle.digest("SHA-256", new TextEncoder().encode(value));
  return Array.from(new Uint8Array(digest), (v) => v.toString(16).padStart(2, "0")).join("");
};

const readJson = async (request: Request): Promise<Record<string, unknown> | null> => {
  const length = Number(request.headers.get("content-length") || "0");
  if (length > MAX_JSON_BYTES) return null;
  try {
    const body = await request.text();
    if (new TextEncoder().encode(body).byteLength > MAX_JSON_BYTES) return null;
    const value: unknown = JSON.parse(body);
    return value !== null && typeof value === "object" && !Array.isArray(value)
      ? value as Record<string, unknown>
      : null;
  } catch {
    return null;
  }
};

const bearer = (request: Request): string | null => {
  const value = request.headers.get("authorization") || "";
  const match = /^Bearer ([a-f0-9]{64})$/i.exec(value);
  return match?.[1] ?? null;
};

const validPublicKey = (value: unknown): value is string =>
  typeof value === "string" && /^[A-Za-z0-9_-]{43}$/.test(value);

const validCiphertext = (value: unknown): value is string =>
  typeof value === "string" && value.length >= 16 && value.length <= 1_000_000 &&
  /^[A-Za-z0-9_-]+$/.test(value);

const validNonce = (value: unknown): value is string =>
  typeof value === "string" && /^[A-Za-z0-9_-]{16}$/.test(value);

async function authenticateDevice(request: Request, env: Env) {
  const token = bearer(request);
  if (!token) return null;
  const row = await env.DB.prepare(
    "SELECT id FROM devices WHERE device_token_hash = ? AND revoked_at IS NULL",
  ).bind(await sha256(token)).first<{ id: string }>();
  if (row) {
    await env.DB.prepare("UPDATE devices SET last_seen_at = ? WHERE id = ?")
      .bind(Math.floor(Date.now() / 1000), row.id).run();
  }
  return row;
}

export default {
  async fetch(request: Request, env: Env): Promise<Response> {
    const url = new URL(request.url);
    const now = Math.floor(Date.now() / 1000);
    const origin = request.headers.get("Origin");
    const allowedOrigin = env.PORTAL_ORIGIN || url.origin;
    const respond = (data: unknown, status = 200) => json(data, status, origin, allowedOrigin);

    if (request.method === "OPTIONS") {
      if (!origin || origin !== allowedOrigin) {
        return new Response(null, { status: 403, headers: { "vary": "Origin" } });
      }
      return new Response(null, { status: 204, headers: {
        "access-control-allow-origin": allowedOrigin,
        "access-control-allow-headers": "authorization, content-type",
        "access-control-allow-methods": "GET, POST, PUT, OPTIONS",
        "access-control-max-age": "600",
        "vary": "Origin",
      }});
    }

    if (request.method === "GET" && url.pathname === "/health") {
      try {
        await env.DB.prepare("SELECT 1").first();
        return respond({ ok: true, service: "aria-vpn-sync", database: "ok" });
      } catch {
        return respond({ ok: false, service: "aria-vpn-sync", database: "unavailable" }, 503);
      }
    }

    if (request.method === "POST" && url.pathname === "/v1/devices/register") {
      const body = await readJson(request);
      if (!body || (body.display_name !== undefined &&
          (typeof body.display_name !== "string" || body.display_name.length > 80))) {
        return respond({ error: "invalid_request" }, 400);
      }
      const id = crypto.randomUUID();
      const token = randomToken();
      try {
        await env.DB.prepare(
          "INSERT INTO devices (id, display_name, device_token_hash, created_at) VALUES (?, ?, ?, ?)",
        ).bind(id, body.display_name ?? null, await sha256(token), now).run();
        return respond({ device_id: id, device_token: token });
      } catch {
        return respond({ error: "registration_failed" }, 503);
      }
    }

    if (request.method === "POST" && url.pathname === "/v1/pairing/create") {
      const device = await authenticateDevice(request, env);
      if (!device) return respond({ error: "unauthorized" }, 401);
      const body = await readJson(request);
      if (!body || !validPublicKey(body.tv_public_key)) {
        return respond({ error: "invalid_public_key" }, 400);
      }
      const id = crypto.randomUUID();
      const code = String(crypto.getRandomValues(new Uint32Array(1))[0] % 100_000_000)
        .padStart(8, "0");
      const expiresAt = now + PAIR_TTL_SECONDS;
      try {
        await env.DB.prepare(
          "INSERT INTO pairing_sessions (id, device_id, code_hash, tv_public_key, expires_at, created_at) VALUES (?, ?, ?, ?, ?, ?)",
        ).bind(id, device.id, await sha256(code), body.tv_public_key, expiresAt, now).run();
        return respond({ pairing_id: id, pairing_code: code, expires_at: expiresAt });
      } catch {
        return respond({ error: "pairing_unavailable" }, 503);
      }
    }

    if (request.method === "POST" && url.pathname === "/v1/pairing/claim") {
      const body = await readJson(request);
      if (!body || (body.pairing_id !== undefined &&
          (typeof body.pairing_id !== "string" || !/^[0-9a-f-]{36}$/i.test(body.pairing_id))) ||
          typeof body.code !== "string" || !/^\\d{8}$/.test(body.code) ||
          !validPublicKey(body.mobile_public_key)) {
        return respond({ error: "invalid_request" }, 400);
      }

      // Limit code-only discovery attempts by source IP (hashed before storage).
      const sourceIp = request.headers.get("CF-Connecting-IP") || "unknown";
      const ipHash = await sha256("aria-pairing-claim|" + sourceIp);
      const limit = await env.DB.prepare(
        "INSERT INTO pairing_claim_limits (ip_hash, window_started_at, attempts) VALUES (?, ?, 1) " +
        "ON CONFLICT(ip_hash) DO UPDATE SET " +
        "window_started_at = CASE WHEN pairing_claim_limits.window_started_at <= ? THEN excluded.window_started_at ELSE pairing_claim_limits.window_started_at END, " +
        "attempts = CASE WHEN pairing_claim_limits.window_started_at <= ? THEN 1 ELSE pairing_claim_limits.attempts + 1 END " +
        "RETURNING attempts",
      ).bind(ipHash, now, now - 60, now - 60).first<{ attempts: number }>();
      if (!limit || limit.attempts > 10) return respond({ error: "claim_rate_limited" }, 429);

      const codeHash = await sha256(body.code);
      let session: {
        id: string; code_hash: string; tv_public_key: string;
        expires_at: number; attempts: number; claimed_at: number | null;
      } | null = null;

      if (typeof body.pairing_id === "string") {
        session = await env.DB.prepare(
          "SELECT id, code_hash, tv_public_key, expires_at, attempts, claimed_at FROM pairing_sessions WHERE id = ?",
        ).bind(body.pairing_id).first<typeof session>();
      } else {
        const matches = await env.DB.prepare(
          "SELECT id, code_hash, tv_public_key, expires_at, attempts, claimed_at FROM pairing_sessions WHERE code_hash = ? AND expires_at > ? AND claimed_at IS NULL AND attempts < ? LIMIT 2",
        ).bind(codeHash, now, MAX_ATTEMPTS).all<NonNullable<typeof session>>();
        if (matches.results.length === 1) session = matches.results[0];
      }

      if (!session || session.expires_at <= now || session.claimed_at !== null ||
          session.attempts >= MAX_ATTEMPTS || session.code_hash !== codeHash) {
        if (session && session.claimed_at === null && session.expires_at > now) {
          await env.DB.prepare("UPDATE pairing_sessions SET attempts = attempts + 1 WHERE id = ? AND claimed_at IS NULL")
            .bind(session.id).run();
        }
        return respond({ error: "pairing_invalid_or_expired" }, 400);
      }

      const uploadToken = randomToken();
      const uploadExpiresAt = now + UPLOAD_TTL_SECONDS;
      const claimed = await env.DB.prepare(
        "UPDATE pairing_sessions SET claimed_at = ?, mobile_public_key = ?, upload_token_hash = ?, upload_expires_at = ? WHERE id = ? AND claimed_at IS NULL AND expires_at > ? AND attempts < ?",
      ).bind(now, body.mobile_public_key, await sha256(uploadToken), uploadExpiresAt,
        session.id, now, MAX_ATTEMPTS).run();
      if (!claimed.meta.changes) return respond({ error: "pairing_invalid_or_expired" }, 400);
      return respond({ pairing_id: session.id, tv_public_key: session.tv_public_key, upload_token: uploadToken, upload_expires_at: uploadExpiresAt });
    }

    const statusMatch = /^\/v1\/pairing\/([0-9a-f-]{36})\/status$/i.exec(url.pathname);
    if (request.method === "GET" && statusMatch) {
      const device = await authenticateDevice(request, env);
      if (!device) return respond({ error: "unauthorized" }, 401);
      const session = await env.DB.prepare(
        "SELECT mobile_public_key, claimed_at, expires_at FROM pairing_sessions WHERE id = ? AND device_id = ?",
      ).bind(statusMatch[1], device.id).first<{
        mobile_public_key: string | null; claimed_at: number | null; expires_at: number;
      }>();
      if (!session || session.expires_at <= now) return respond({ error: "pairing_not_found" }, 404);
      return respond({ claimed: session.claimed_at !== null, mobile_public_key: session.mobile_public_key });
    }

    if (request.method === "PUT" && url.pathname === "/v1/sync/upload") {
      const body = await readJson(request);
      if (!body || typeof body.pairing_id !== "string" ||
          !/^[0-9a-f-]{36}$/i.test(body.pairing_id) ||
          typeof body.upload_token !== "string" || !/^[a-f0-9]{64}$/i.test(body.upload_token) ||
          !validCiphertext(body.ciphertext) || !validNonce(body.nonce) ||
          body.schema_version !== 1) {
        return respond({ error: "invalid_request" }, 400);
      }
      try {
        const tokenHash = await sha256(body.upload_token);
        // D1 batch is transactional: only persist a payload for a still-valid
        // one-time token, then consume that token in the same transaction.
        const results = await env.DB.batch([
          env.DB.prepare(
            "INSERT INTO sync_payloads (device_id, ciphertext, nonce, schema_version, updated_at) SELECT device_id, ?, ?, 1, ? FROM pairing_sessions WHERE id = ? AND upload_token_hash = ? AND upload_expires_at > ? AND claimed_at IS NOT NULL ON CONFLICT(device_id) DO UPDATE SET ciphertext = excluded.ciphertext, nonce = excluded.nonce, schema_version = 1, updated_at = excluded.updated_at",
          ).bind(body.ciphertext, body.nonce, now, body.pairing_id, tokenHash, now),
          env.DB.prepare(
            "UPDATE pairing_sessions SET upload_token_hash = NULL WHERE id = ? AND upload_token_hash = ? AND upload_expires_at > ? AND claimed_at IS NOT NULL",
          ).bind(body.pairing_id, tokenHash, now),
        ]);
        if (!results[0].meta.changes || !results[1].meta.changes) {
          return respond({ error: "upload_token_invalid_or_expired" }, 401);
        }
        return respond({ ok: true, updated_at: now });
      } catch {
        return respond({ error: "sync_write_failed" }, 503);
      }
    }

    if (request.method === "GET" && url.pathname === "/v1/sync/download") {
      const device = await authenticateDevice(request, env);
      if (!device) return respond({ error: "unauthorized" }, 401);
      const payload = await env.DB.prepare(
        "SELECT ciphertext, nonce, schema_version, updated_at FROM sync_payloads WHERE device_id = ?",
      ).bind(device.id).first<{
        ciphertext: string; nonce: string; schema_version: number; updated_at: number;
      }>();
      return payload ? respond(payload) : respond({ error: "sync_empty" }, 404);
    }

    return respond({ error: "not_found" }, 404);
  },
};
