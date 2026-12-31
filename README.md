# Madruga SmartPOS Android

Native Android point-of-sale application for Mercado Pago Point Smart terminals.

This repository contains the Android application only. The Laravel backend, business rules, product catalog, inventory, order validation, and payment orchestration remain in the `madruga-distro` repository.

## Responsibilities

- Provide a fast native point-of-sale interface for terminal operators.
- Display product categories and catalog items from the Laravel API.
- Support product search and cart management.
- Keep displayed stock and prices informational; the backend remains authoritative.
- Create pending orders through the authenticated Laravel API.
- Integrate the official Mercado Pago SmartApp SDK after the integration kit and application identifiers are supplied by Mercado Pago.

## Repositories

- Backend: https://github.com/4gu14r/madruga-distro
- Android app: https://github.com/4gu14r/madruga-smartapp-android

## Branch strategy

- `main`: production-ready releases only.
- `dev`: integration and homologation.
- `feature/*`: isolated development branches created from `dev`; changes return to `dev` through pull requests.

## Technology

- Kotlin and Jetpack Compose.
- Android Gradle Plugin 9.4.1.
- Kotlin Compose compiler plugin 2.5.0.
- Gradle 9.6.0.
- Minimum Android API 31 for the Point Smart N950 target.
- No dependency on Google Play Services or Firebase.

## Local build

Open the repository in Android Studio or run:

```bash
./gradlew :app:assembleDebug
```

The release build only allows HTTPS API endpoints. The debug build also permits HTTP for isolated development environments.

## Terminal configuration

On first launch, configure the base URL of the Laravel application and the terminal's Sanctum API token. The token is encrypted at rest using the Android Keystore and is not embedded in the APK or stored in the repository.

The base URL must point to the Laravel host, without the `/api` suffix. For example:

```text
https://madruga.example.com
```

The application uses these endpoints:

- `GET /api/v1/catalog/categories`
- `GET /api/v1/catalog/products`
- `POST /api/v1/sales/orders` — creates a local pending order and reserves stock.
- `POST /api/v1/sales/orders/{public_id}/point-payment` — asks Laravel to send the order to the configured Point terminal.
- `GET /api/v1/sales/orders/{public_id}` — reads payment status and lets Laravel reconcile a missed webhook.

Order creation sends an `Idempotency-Key` header. Prices and inventory are always recalculated by the Laravel backend. The app polls the authenticated status endpoint every ten seconds after a Point order has been created; Laravel rate-limits provider reconciliation to the same interval.

A pending order becomes paid only after Laravel confirms the provider order and records the sale/stock movement. `paid_stock_conflict` means Mercado Pago confirmed payment, but the inventory needs manual reconciliation. The UI must never ask the operator to charge again in this state.

## Mercado Pago Point integration

The Android client does **not** call Mercado Pago directly and does not embed an Access Token, terminal ID, webhook secret, or Point SDK. It sends the pending order to Laravel, and Laravel calls the official Point Orders API.

The backend integration is disabled by default. An administrator must configure the server-side credentials and the correct Point terminal before enabling it. The Point Smart 2 must be in integrated **PDV** mode to receive API Orders; this application never changes the terminal mode. Confirm the current terminal setup with the responsible operator before enabling production payments.

No real charge is created by the Android CI or local build. Use a test environment and an approved test terminal before enabling production.

## Security

Never commit API tokens, Mercado Pago credentials, signing keys, keystores, or terminal-specific secrets. Configure sensitive values outside version control.

## Project status

The first implementation stage covers API configuration, catalog browsing, search, category filters, stock-aware cart management, and pending order creation. The payment flow and Mercado Pago homologation remain pending the official integration kit and a development terminal.
