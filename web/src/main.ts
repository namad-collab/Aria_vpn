import "./style.css";
import { x25519 } from "@noble/curves/ed25519";
import { hkdf } from "@noble/hashes/hkdf";
import { sha256 } from "@noble/hashes/sha2";

type PairingState = {
  workerUrl: string;
  pairingId: string;
  code: string;
  uploadToken: string;
  aesKey: Uint8Array;
  confirmationCode: string;
};

const app = document.querySelector<HTMLDivElement>("#app")!;
const enc = new TextEncoder();
const apiDefault = (import.meta as ImportMeta & { env: { VITE_API_BASE_URL?: string } }).env.VITE_API_BASE_URL ?? "";

function takeQrFragment(): { pairingId: string; code: string } | null {
  const fragment = new URLSearchParams(location.hash.slice(1));
  const pairingId = fragment.get("pairing_id");
  const code = fragment.get("code");
  if (location.hash) history.replaceState(null, "", location.pathname + location.search);
  if (pairingId && /^[0-9a-f-]{36}$/i.test(pairingId) && code && /^\d{8}$/.test(code)) {
    return { pairingId, code };
  }
  return null;
}

const qrEntry = takeQrFragment();
let pairing: PairingState | null = null;

function base64url(bytes: Uint8Array): string {
  let binary = "";
  bytes.forEach((byte) => binary += String.fromCharCode(byte));
  return btoa(binary).replace(/\+/g, "-").replace(/\//g, "_").replace(/=+$/g, "");
}

function fromBase64url(value: string): Uint8Array {
  const normalized = value.replace(/-/g, "+").replace(/_/g, "/");
  const binary = atob(normalized + "=".repeat((4 - normalized.length % 4) % 4));
  return Uint8Array.from(binary, (char) => char.charCodeAt(0));
}

async function api<T>(base: string, path: string, init: RequestInit = {}): Promise<T> {
  const response = await fetch(base.replace(/\/+$/, "") + path, {
    ...init,
    headers: { "content-type": "application/json", ...(init.headers ?? {}) },
    cache: "no-store",
    credentials: "omit",
    referrerPolicy: "no-referrer"
  });
  const body = await response.json().catch(() => ({}));
  if (!response.ok) throw new Error(typeof body.error === "string" ? body.error : "درخواست ناموفق بود.");
  return body as T;
}

function setStatus(message: string, kind: "info" | "error" | "success" = "info") {
  const status = document.querySelector<HTMLElement>("#status");
  if (status) {
    status.textContent = message;
    status.dataset.kind = kind;
  }
}

function render() {
  app.innerHTML = `
    <main class="shell">
      <header class="topbar">
        <div class="brand-mark">A</div>
        <div><strong>ARIA VPN</strong><span>همگام‌سازی امن دستگاه‌ها</span></div>
        <span class="secure">رمزنگاری سرتاسری</span>
      </header>
      <section class="panel">
        <div class="eyebrow">اتصال تلویزیون به موبایل</div>
        <h1>سرورهایت را همگام‌سازی کن</h1>
        <p class="intro">کد نمایش‌داده‌شده روی تلویزیون را وارد کن یا این صفحه را با QR تلویزیون باز کن. هر دو روش به یک نشست متصل می‌شوند.</p>
        <label for="apiBase">نشانی سرویس همگام‌سازی</label>
        <input id="apiBase" type="url" dir="ltr" placeholder="https://your-worker.example.workers.dev" value="${escapeHtml(apiDefault)}" autocomplete="url" />
        <div class="two-fields">
          <div><label for="pairingId">شناسه نشست</label><input id="pairingId" dir="ltr" placeholder="شناسه روی تلویزیون" value="${escapeHtml(qrEntry?.pairingId ?? "")}" /></div>
          <div><label for="pairCode">کد ۸ رقمی</label><input id="pairCode" dir="ltr" inputmode="numeric" maxlength="8" placeholder="۰۰۰۰۰۰۰۰" value="${escapeHtml(qrEntry?.code ?? "")}" /></div>
        </div>
        <button id="connect" class="primary">اتصال به تلویزیون</button>
        <div id="status" class="status" role="status" aria-live="polite">پس از اتصال، کد تأیید روی هر دو دستگاه نمایش داده می‌شود.</div>
        <div id="syncArea" hidden>
          <div class="confirmation">
            <span>کد تأیید دو دستگاه</span>
            <strong id="confirmationCode" dir="ltr">••••••••</strong>
            <p>فقط اگر این کد دقیقاً با کد روی تلویزیون یکسان است، ادامه بده.</p>
          </div>
          <label for="serverLines">لینک‌ها یا کانفیگ‌هایی که خودت می‌خواهی منتقل کنی</label>
          <textarea id="serverLines" rows="6" dir="ltr" placeholder="هر لینک را در یک خط وارد کن"></textarea>
          <label class="check"><input id="verified" type="checkbox" /> کد تأیید روی موبایل و تلویزیون یکسان است.</label>
          <button id="upload" class="primary" disabled>رمزنگاری و همگام‌سازی</button>
        </div>
        <p class="footnote">اطلاعات اتصال فقط در مرورگر رمزنگاری می‌شود. سرویس واسط محتوای رمزگشایی‌نشده را ذخیره می‌کند و به رمزهای عبور یا کلیدهای خصوصی دسترسی ندارد.</p>
      </section>
      <footer>Aria VPN · نسخه آزمایشی پنل وب</footer>
    </main>`;
  document.querySelector<HTMLButtonElement>("#connect")!.addEventListener("click", connect);
  document.querySelector<HTMLInputElement>("#verified")!.addEventListener("change", (event) => {
    document.querySelector<HTMLButtonElement>("#upload")!.disabled =
      !(event.currentTarget as HTMLInputElement).checked;
  });
  document.querySelector<HTMLButtonElement>("#upload")!.addEventListener("click", upload);
}

function escapeHtml(value: string): string {
  return value.replace(/[&<>"']/g, (char) => ({ "&": "&amp;", "<": "&lt;", ">": "&gt;", '"': "&quot;", "'": "&#39;" })[char]!);
}

async function connect() {
  const base = document.querySelector<HTMLInputElement>("#apiBase")!.value.trim();
  const pairingId = document.querySelector<HTMLInputElement>("#pairingId")!.value.trim();
  const code = document.querySelector<HTMLInputElement>("#pairCode")!.value.trim();
  if (!/^https:\/\//i.test(base) && !/^http:\/\/localhost(?::\d+)?$/i.test(base)) {
    setStatus("نشانی سرویس باید HTTPS باشد (به‌جز localhost برای توسعه).", "error"); return;
  }
  if (!/^[0-9a-f-]{36}$/i.test(pairingId) || !/^\d{8}$/.test(code)) {
    setStatus("شناسه نشست و کد هشت‌رقمی را بررسی کن.", "error"); return;
  }
  const button = document.querySelector<HTMLButtonElement>("#connect")!;
  button.disabled = true;
  setStatus("در حال برقراری ارتباط امن...");
  let privateKey: Uint8Array | null = null;
  let shared: Uint8Array | null = null;
  try {
    privateKey = crypto.getRandomValues(new Uint8Array(32));
    const publicKey = x25519.getPublicKey(privateKey);
    const claim = await api<{ pairing_id: string; upload_token: string; tv_public_key: string }>(base, "/v1/pairing/claim", {
      method: "POST",
      body: JSON.stringify({ pairing_id: pairingId, code, mobile_public_key: base64url(publicKey) })
    });
    if (!claim.tv_public_key) throw new Error("کلید عمومی تلویزیون از سرویس دریافت نشد.");
    shared = x25519.getSharedSecret(privateKey, fromBase64url(claim.tv_public_key));
    const aesKey = hkdf(sha256, shared, enc.encode(pairingId), enc.encode("aria-vpn-sync-v1"), 32);
    const fingerprint = sha256(new Uint8Array([...aesKey, ...enc.encode("aria-vpn-confirm-v1")]));
    const number = (((fingerprint[0] * 0x1000000) + (fingerprint[1] << 16) + (fingerprint[2] << 8) + fingerprint[3]) >>> 0) % 100000000;
    pairing = { workerUrl: base, pairingId, code, uploadToken: claim.upload_token, aesKey, confirmationCode: String(number).padStart(8, "0") };
    document.querySelector<HTMLElement>("#confirmationCode")!.textContent = pairing.confirmationCode;
    document.querySelector<HTMLElement>("#syncArea")!.hidden = false;
    setStatus("اتصال برقرار شد. کد تأیید را با تلویزیون مقایسه کن.", "success");
    document.querySelector<HTMLInputElement>("#apiBase")!.disabled = true;
  } catch (error) {
    setStatus(error instanceof Error ? error.message : "اتصال ناموفق بود.", "error");
  } finally {
    privateKey?.fill(0);
    shared?.fill(0);
    button.disabled = false;
  }
}

async function upload() {
  if (!pairing) return;
  const base = pairing.workerUrl;
  const rawInput = document.querySelector<HTMLTextAreaElement>("#serverLines")!.value.trim();
  const lines = rawInput.split(/\r?\n/).map((line) => line.trim()).filter(Boolean);
  if (!rawInput) { setStatus("برای همگام‌سازی، دست‌کم یک لینک یا متن اشتراک وارد کن.", "error"); return; }
  const individualLinks = lines.every((line) => /^(ssh|vmess|vless|trojan|ss):\/\//i.test(line));
  const entries = individualLinks ? lines : [rawInput];
  if (entries.length > 200) { setStatus("حداکثر ۲۰۰ لینک قابل انتقال است.", "error"); return; }
  const button = document.querySelector<HTMLButtonElement>("#upload")!;
  button.disabled = true;
  setStatus("در حال رمزنگاری و ارسال...");
  try {
    const servers = entries.map((share_uri, index) => ({
      id: crypto.randomUUID(),
      name: `سرور ${index + 1}`,
      share_uri
    }));
    const payload = enc.encode(JSON.stringify({ schema_version: 1, generated_at: new Date().toISOString(), servers }));
    const nonce = crypto.getRandomValues(new Uint8Array(12));
    const key = await crypto.subtle.importKey("raw", pairing.aesKey, "AES-GCM", false, ["encrypt"]);
    const aad = enc.encode(`aria-vpn-sync-v1|${pairing.pairingId}|1`);
    const encrypted = new Uint8Array(await crypto.subtle.encrypt({ name: "AES-GCM", iv: nonce, additionalData: aad, tagLength: 128 }, key, payload));
    await api(base, "/v1/sync/upload", {
      method: "PUT",
      body: JSON.stringify({
        pairing_id: pairing.pairingId,
        upload_token: pairing.uploadToken,
        ciphertext: base64url(encrypted),
        nonce: base64url(nonce),
        schema_version: 1
      })
    });
    pairing.aesKey.fill(0);
    pairing = null;
    setStatus("اطلاعات به‌صورت رمزنگاری‌شده ارسال شد. تلویزیون می‌تواند آن را دریافت کند.", "success");
    document.querySelector<HTMLTextAreaElement>("#serverLines")!.value = "";
    document.querySelector<HTMLInputElement>("#verified")!.checked = false;
    document.querySelector<HTMLElement>("#syncArea")!.hidden = true;
  } catch (error) {
    setStatus(error instanceof Error ? error.message : "همگام‌سازی ناموفق بود.", "error");
    button.disabled = false;
  }
}

render();
