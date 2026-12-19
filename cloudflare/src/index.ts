export interface Env {
  DB: D1Database;
  APP_ENV?: string;
}

const json = (data: unknown, status = 200): Response =>
  new Response(JSON.stringify(data), {
    status,
    headers: {
      "content-type": "application/json; charset=utf-8",
      "cache-control": "no-store",
      "x-content-type-options": "nosniff",
    },
  });

export default {
  async fetch(request: Request, env: Env): Promise<Response> {
    const url = new URL(request.url);

    if (request.method === "GET" && url.pathname === "/health") {
      try {
        await env.DB.prepare("SELECT 1").first();
        return json({ ok: true, service: "aria-vpn-sync", database: "ok" });
      } catch {
        return json({ ok: false, service: "aria-vpn-sync", database: "unavailable" }, 503);
      }
    }

    return json({ error: "not_found" }, 404);
  },
};
