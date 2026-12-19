# Cloudflare Worker + D1 + Web Portal

این پروژه با یک Worker منتشر می‌شود که هم API همگام‌سازی و هم پنل وب را روی یک Origin امن میزبانی می‌کند. فایل‌های Vite در `../web/dist` ساخته و به‌عنوان Workers Static Assets منتشر می‌شوند.

## یک‌بار آماده‌سازی Cloudflare

1. در Cloudflare یک D1 database با نام دقیق `aria-vpn-sync` بسازید.
2. شناسه D1 را از داشبورد کپی کنید.
3. در GitHub repository به مسیر **Settings → Secrets and variables → Actions** بروید.
4. این Repository Variables را اضافه کنید:
   - `CLOUDFLARE_ACCOUNT_ID`: شناسه حساب Cloudflare
   - `D1_DATABASE_ID`: شناسه دیتابیس `aria-vpn-sync`
5. در بخش **Secrets** این مقدار را اضافه کنید:
   - `CLOUDFLARE_API_TOKEN`: توکن مخصوص استقرار

توکن CI باید دسترسی Workers Scripts: Edit و D1: Edit و Account Settings: Read داشته باشد. برای ساخت Worker در اولین انتشار، سطح دسترسی Workers Admin لازم است؛ پس از ایجاد Worker می‌توان توکن را به سطح Editor برای همان Worker کاهش داد. هیچ‌کدام از این مقادیر را در مخزن commit نکنید.

## انتشار خودکار

پس از تنظیم سه مقدار بالا، از تب **Actions** گردش‌کار **Deploy Cloudflare** را با گزینه **Run workflow** اجرا کنید. گردش‌کار:
1. پنل وب را build می‌کند.
2. نوع‌سنجی Worker را اجرا می‌کند.
3. migrationهای D1 را روی دیتابیس راه دور اعمال می‌کند.
4. Worker و پنل وب را با هم منتشر می‌کند.

بعد از اولین انتشار، نشانی Worker در خروجی مرحله deploy نمایش داده می‌شود. همان نشانی HTTPS را هم در فیلد «نشانی سرویس و پنل وب Aria VPN» تلویزیون وارد کنید و هم برای بازکردن پنل در موبایل استفاده کنید.

## بررسی سلامت

```
GET https://YOUR-WORKER-DOMAIN/health
```

پاسخ موفق باید شامل `ok: true` و `database: "ok"` باشد.

## API

| Method | Path | کاربرد |
| --- | --- | --- |
| POST | `/v1/devices/register` | ثبت تلویزیون و دریافت توکن دستگاه |
| POST | `/v1/pairing/create` | ساخت کد موقت با کلید عمومی تلویزیون |
| POST | `/v1/pairing/claim` | ثبت کلید عمومی موبایل و دریافت کلید عمومی تلویزیون |
| GET | `/v1/pairing/{id}/status` | بررسی وضعیت جفت‌سازی توسط تلویزیون |
| PUT | `/v1/sync/upload` | دریافت payload رمزنگاری‌شده با توکن یک‌بارمصرف |
| GET | `/v1/sync/download` | دریافت payload رمزنگاری‌شده توسط تلویزیون |

کد جفت‌سازی پنج دقیقه اعتبار دارد و پس از پنج تلاش ناموفق پذیرفته نمی‌شود. توکن آپلود حداکثر ده دقیقه اعتبار دارد و در همان تراکنش ذخیره payload مصرف می‌شود.

## امنیت

- D1 فقط metadata، هش توکن‌ها، کلیدهای عمومی موقت و ciphertext را نگه می‌دارد.
- لینک اشتراک، رمز عبور و کلید خصوصی نباید به‌صورت متن ساده به Worker ارسال شوند.
- پنل و API روی یک Origin هستند؛ CORS فقط همان Origin را می‌پذیرد.
- QR فقط pairing ID و کد کوتاه‌عمر را در URL fragment دارد و مرورگر fragment را بلافاصله از نوار آدرس پاک می‌کند.
- توکن دستگاه در فضای رمزنگاری‌شده Android Keystore نگهداری می‌شود.
