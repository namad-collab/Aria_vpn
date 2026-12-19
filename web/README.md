# Aria VPN pairing portal

پنل وب واکنش‌گرا برای اتصال موبایل به تلویزیون. این پنل به‌صورت Static Assets همراه همان Cloudflare Worker منتشر می‌شود؛ بنابراین پنل و API یک Origin دارند و نیازی به تنظیم CORS برای دامنه جداگانه نیست.

## توسعه محلی

```sh
cd web
npm install
npm run dev
```

در نسخه انتشار، API از `window.location.origin` فراخوانی می‌شود؛ پنل و API باید روی یک Worker origin باشند.

## انتشار

انتشار یکپارچه از طریق GitHub Actions انجام می‌شود. خروجی Vite در `web/dist` ساخته شده و Wrangler همان فایل‌ها را در کنار Worker و D1 منتشر می‌کند. مراحل ساخت و انتشار در `.github/workflows/cloudflare-deploy.yml` قرار دارد.

- دامنه پنل وب و Worker یکی است.
- QR فقط شناسه نشست و کد کوتاه‌عمر را در URL fragment حمل می‌کند.
- اطلاعات اتصال در مرورگر رمزنگاری می‌شود و فقط ciphertext به Worker می‌رسد.
- هیچ سرور یا اشتراک پیش‌فرضی داخل برنامه وجود ندارد.
