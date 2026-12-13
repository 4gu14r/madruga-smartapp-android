# Madruga SmartApp Android

Native Android Mini App for Mercado Pago Point Smart terminals.

This repository contains the Android application only. The Laravel backend, business rules, product catalog, inventory, order validation, and payment orchestration remain in the `madruga-distro` repository.

## Responsibilities

- Provide a fast native point-of-sale interface for terminal operators.
- Display product categories and catalog items from the Laravel API.
- Support product search and cart management.
- Keep displayed stock and prices informational; the backend remains authoritative.
- Create pending orders through the authenticated Laravel API.
- Integrate the official Mercado Pago SmartApp SDK when the required integration kit and credentials are available.

## Repositories

- Backend: https://github.com/4gu14r/madruga-distro
- Android Mini App: https://github.com/4gu14r/madruga-smartapp-android

## Branch strategy

- `main`: production-ready releases only.
- `dev`: integration and homologation.
- `feature/*`: isolated development branches created from `dev`; changes return to `dev` through pull requests.

## Project status

Repository initialized. The Android application is developed on feature branches and promoted to `dev` after validation. No production release is available yet.

## Security

Never commit API tokens, Mercado Pago credentials, signing keys, keystores, or terminal-specific secrets. Configure sensitive values outside version control.
