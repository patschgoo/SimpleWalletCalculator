# SimpleWallet

A simple Android wallet calculator: log what you spend, see what's left of your monthly limit, keep balances per account and your savings. In English and German, with other currencies, travel mode, goals, reminders and an app lock.

Made by patschgo.

## Install

Download the newest APK from the [latest release](../../releases/tag/latest). Settings › About › “Check for updates” updates the app from inside; your data stays.

## Build

- `core/`: pure Kotlin money logic with unit tests (`gradle :core:test`).
- `app/`: Jetpack Compose UI. GitHub Actions builds the APK on every push; only `main` publishes the release.
- Every text shown in the app goes through `tr()` / `trAs()` and needs a German entry in `app/.../ui/Tr.kt`. `GermanTextTest` fails when one is missing.
