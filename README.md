<p align="center">
  <img src="extension/public/icons/icon-128.png" alt="" width="96">
</p>

<h1 align="center">Lapinette</h1>

<p align="center">Small reminders for the browser and the phone, kept in step by your own server.</p>

# Parts

| Folder | |
|---|---|
| `extension` | The browser extension, for Chromium browsers and Firefox |
| `android` | The Android app, for Android 8 and later |
| `server` | The server both apps sync with, one program and one SQLite file |
| `deploy` | The server's Docker image, its compose file and the reverse proxy settings |

Each app also works alone, without a server.

# Server

In `deploy`:

```sh
docker compose up -d
docker compose exec server lapinette-server token create extension
```

The second command prints a token once. Make one for each app, then enter it with the server's address in the app's settings. The server listens on `127.0.0.1:8470` only, so it needs a reverse proxy with HTTPS in front of it. `deploy` has the settings for nginx, Caddy and Apache.

[First steps](docs/first-steps.md) shows the API one command at a time, and [the API reference](docs/api.md) lists all of it.

# Building

| Part | Needs | Command | Result |
|---|---|---|---|
| Extension | Node 24 and pnpm | `pnpm install && pnpm build` | `dist/chromium` and `dist/firefox` |
| Android app | JDK 21 and the Android SDK | `./gradlew assembleDebug` | `app/build/outputs/apk/debug` |
| Server | Rust 1.100 | `cargo build --release` | `target/release/lapinette-server` |

Run each command in that part's folder, and the server's at the root.

# Releases

The server and both apps share one version. It is in `Cargo.toml`, `extension/package.json` and `android/app/build.gradle.kts`. Pushing a tag like `v0.1.0` publishes the server's image as `ghcr.io/synaelle/lapinette`.
