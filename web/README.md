# Aria VPN pairing portal

Responsive browser portal for the TV-to-mobile pairing flow. It supports both manual entry of the TV pairing ID + eight-digit code and QR links that prefill those same fields from the URL fragment.

## Development

```sh
cd web
npm install
npm run dev
```

Set `VITE_API_BASE_URL` to the HTTPS Cloudflare Worker URL when building/deploying. The portal requires a secure browser context (HTTPS; localhost is allowed for development).

## Cloudflare Pages deployment

Connect this public GitHub repository to Cloudflare Pages and use:
- Root directory: `web`
- Build command: `npm install && npm run build`
- Build output directory: `dist`
- Environment variable: `VITE_API_BASE_URL` = the deployed Worker base URL

After Pages assigns the final HTTPS domain, set `PORTAL_ORIGIN` in the Worker to that exact origin and redeploy the Worker. The `public/_headers` file supplies the portal security headers. Do not use the placeholder origin in production.

## Security behavior

- QR values are read from the URL fragment and removed from browser history immediately.
- The portal uses an ephemeral X25519 key, HKDF-SHA256, and AES-256-GCM.
- The confirmation code must be compared with the code shown on the TV before the user enables upload.
- The worker receives ciphertext only; connection strings are encrypted in the browser.
- No server profiles are bundled. The user enters their own connection links.
- Do not deploy until the Worker CORS origin is restricted to the exact portal origin.

## Integration status

This is the first browser UI implementation. The Worker claim response must include the TV public key for the client-side key agreement; the current API implementation needs that response field and the TV app still needs its pairing screen, QR generator, confirmation UI, and encrypted download/decryption integration. Treat end-to-end pairing as not yet complete.
