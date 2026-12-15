<div align="center">

# KestrelVPN

**An Android VPN client that benchmarks a public subscription in short, ping-first chunks and connects you to the best working server — built on Kotlin, Jetpack Compose and the sing-box core.**

[![Build](https://github.com/alirezaseza/KestrelVPN/actions/workflows/build.yml/badge.svg)](https://github.com/alirezaseza/KestrelVPN/actions/workflows/build.yml)
[![License: GPL v3](https://img.shields.io/badge/license-GPLv3-blue.svg)](LICENSE)
![Android](https://img.shields.io/badge/Android-7.0%2B%20(API%2024)-3DDC84?logo=android&logoColor=white)
![Kotlin](https://img.shields.io/badge/Kotlin-2.1.20-7F52FF?logo=kotlin&logoColor=white)
![Compose](https://img.shields.io/badge/Jetpack%20Compose-Material%203-4285F4?logo=jetpackcompose&logoColor=white)
![sing-box](https://img.shields.io/badge/sing--box-v1.11.15-orange)
![Tests](https://img.shields.io/badge/unit%20tests-180%2B-brightgreen)

English · [فارسی](README.fa.md)

</div>

---

## Table of contents

- [Why KestrelVPN](#why-kestrelvpn)
- [Features](#features)
- [How it works](#how-it-works)
- [Supported protocols and transports](#supported-protocols-and-transports)
- [Privacy and security](#privacy-and-security)
- [Tech stack](#tech-stack)
- [Project structure](#project-structure)
- [Building from source](#building-from-source)
- [Configuration](#configuration)
- [Running the tests](#running-the-tests)
- [Continuous integration](#continuous-integration)
- [Publishing your own config repo](#publishing-your-own-config-repo)
- [Releasing](#releasing)
- [Project status and known limits](#project-status-and-known-limits)
- [Contributing](#contributing)
- [License and acknowledgements](#license-and-acknowledgements)

---

## Why KestrelVPN

Public proxy subscriptions can contain thousands of entries, and most of them are slow or dead. Testing them all one by one drains battery and data, and picking by ping alone often selects a server that answers fast but moves bytes slowly.

KestrelVPN treats server selection as a staged pipeline: cheap checks first, expensive checks only for the survivors, results cached per network (Wi-Fi vs. each mobile operator), and a scoring model that combines latency, jitter, real download speed and long-term reliability. The result is a one-tap connect to a server that has actually proven itself on your current network.

## Features

**Connection**
- Instant connect to the cached best server; on first run it connects as soon as one good server is found instead of waiting for a full scan.
- Slide-to-connect control, quick-settings tile and a notification action to disconnect.
- Automatic failover when a server stops responding (about 30 s detection). If no backup is available the tunnel stays open and traffic is blocked rather than leaked.
- Always-on VPN supported; system start connects to the best cached server.

**Server ranking**
- Chunked, adaptive-concurrency scheduler that backs off on weak or busy devices.
- Three test intensities (Slow / Medium / Fast), separate defaults for Wi-Fi and mobile data, and a Data Saver mode that skips speed downloads.
- Configurable minimum speed (default 0.2 Mbit/s) and speed-test payload (0.2–0.5 MB).
- **Hunt Mode**: a resumable three-round tournament. By default, Round 1 ping-tests up to 10,000 candidates; Round 2 speed-tests up to 40 survivors; Round 3 rechecks up to five finalists and can repeat the download measurement before selecting a winner. Progress is persisted per network, so interrupted hunts can resume.
- Offline-aware probing: a failed server probe is not recorded as a server failure when the phone is offline or its physical network changed during the test; workers wait and retry instead.
- Silent background ranking (skipped while connected, offline or when Data Saver is on) and periodic subscription refresh through WorkManager.

**Routing and privacy**
- Per-app split tunneling in *bypass selected* or *only selected* mode.
- Optional direct routing for `.ir` domains and well-known Iranian services so banks and local apps keep working.
- Encrypted DNS (DoH) with FakeIP for proxied names, and IPv6 carried through the tunnel.
- Built-in exit-IP check and a redacted, copy-to-clipboard diagnostics log for bug reports.
- No analytics, no ads, no telemetry.

**Interface**
- Jetpack Compose UI with light/dark themes, a radar-style scan view, usage statistics and favorites with custom server names.
- English and Persian with full RTL support.
- "Reduce visual effects" mode (automatically on for low-RAM devices) to keep the UI smooth on older phones.

## How it works

```mermaid
flowchart LR
    A[Subscription URL<br/>HTTPS only] --> B[SubscriptionFetcher]
    B --> C[ProxyLinkParser +<br/>ConfigNormalizer]
    C --> D[(Room database)]
    D --> E[ChunkedTestScheduler /<br/>HuntModeOrchestrator]
    E --> F[ProxyProbePipeline]
    F --> G[ServerScorer]
    G --> D
    D --> H[ServerSelector /<br/>SmartConnectEngine]
    H --> I[KestrelVpnService<br/>TUN + failover]
    I --> J[SingBoxProxyCore<br/>libbox]
```

1. **Fetch.** `SubscriptionFetcher` downloads the list over HTTPS (redirects to HTTP are refused, size capped at 16 MB, HTML and empty bodies rejected). For `raw.githubusercontent.com` URLs it also tries jsDelivr mirrors as fallbacks.
2. **Parse and normalize.** Links are parsed defensively and reduced to a canonical key. Duplicates and links sing-box cannot honour (bad REALITY short ids, unsupported VLESS encryption, TCP header obfuscation) are dropped at import so they never show up as dead servers.
3. **Probe in stages.**
   - *Stage 0* — a TCP/TLS check against the resolved IP address.
   - *Ping* — through a local SOCKS inbound of an embedded sing-box instance that binds to `127.0.0.1` on a random port and requires random per-instance credentials.
   - *Speed* — an optional download test, only for servers that passed ping.
4. **Score.** `ServerScorer` combines the measurements into one 0–100 score:

   | Component | Weight |
   |---|---|
   | Ping | 40 % |
   | Download speed | 35 % |
   | Reliability (exponential moving average of successes) | 15 % |
   | Jitter | 10 % |

   Servers are then tiered as *Excellent*, *Good*, *Slow*, *Dead* or *Untested*. Failed servers enter escalating cooldowns (15 min → 1 h → 6 h → 24 h); healthy results are considered fresh for 15 minutes.
5. **Connect.** `KestrelVpnService` builds a TUN interface (IPv4 and IPv6, split-tunnel plan applied), starts sing-box through libbox, and runs a tunnel health probe that talks only through the tunnel. On failure `FailoverPolicy` picks the next candidate and keeps the TUN open while it switches.

More detail, including the design rules and the refactor plan, is in [`docs/ARCHITECTURE.md`](docs/ARCHITECTURE.md).

## Internal architecture and runtime invariants

KestrelVPN is organized around explicit boundaries between presentation, application orchestration, domain contracts, persistence and the native proxy runtime. The goal is to keep Android lifecycle code and libbox-specific details out of ranking and policy logic, so the parts that decide which server to use can be tested independently from the parts that create a VPN interface.

### Component boundaries

| Boundary | Main components | Responsibility and contract |
|---|---|---|
| Presentation | Compose screens, HomeViewModel, ServerListViewModel, SettingsViewModel | Render state and translate user actions into application commands. Long-running work is exposed as coroutine/Flow state rather than performed in composables. |
| Application orchestration | SmartConnectEngine, HuntModeOrchestrator, ChunkedTestScheduler | Coordinate search, resumable tournament rounds, bounded work and cancellation. These components do not own Android UI widgets. |
| Domain | ProxyConfig, TestResult, ConnectionSnapshot, repository/core interfaces | Represent protocol-independent configuration, measurements and connection state. |
| Data | SubscriptionFetcher, ProxyLinkParser, ConfigNormalizer, Room DAOs, DataStore | Convert untrusted remote text into canonical configuration records, persist measurements and retain user preferences. |
| Probe runtime | ProxyProbePipeline, SingBoxProxyCore, ProbeProtector | Execute isolated measurements through a temporary local sing-box instance, with explicit network binding/protection. |
| VPN runtime | KestrelVpnService, VpnConnectionManager, TunnelHealthProbe, FailoverPolicy | Own the Android VPN service lifecycle, TUN interface, active proxy instance, health checks and server transitions. |
| Platform integration | PlatformBridge, LibboxContract, PlatformNetwork | Adapt Android callbacks and network state to the libbox API expected by the pinned native core. |

Hilt modules provide the object graph. Kotlin Flow carries repository and connection state; Room is the durable store for imported configurations, per-network measurements and resumable hunt state, while DataStore stores user-facing preferences.

### Identity, measurements and network-scoped state

A share link is not used as a database identity. Import passes through parsing and normalization to produce a canonical key. This lets equivalent representations of the same endpoint collapse into one logical configuration while keeping display names and aliases separate from endpoint identity.

Measurements are keyed by both canonical configuration identity and a physical-network identity. Wi-Fi and mobile networks therefore do not share a single global quality verdict. A result that was excellent on one access network is not assumed to be excellent on another. Network identity changes invalidate the assumptions of an in-progress probe rather than silently attributing a network transition to a failed proxy.

The stored result is more than a ping value: it tracks latency, jitter, speed-test completion, score/tier, reliability history and timestamps. The scorer combines current measurements with an exponential moving reliability signal; a missing speed measurement is not equivalent to a measured zero-throughput result.

### Probe pipeline: isolate, measure, commit

The benchmark engine deliberately separates cheap rejection from expensive end-to-end testing:

1. **Preflight / stage 0:** resolve the endpoint and perform a direct TCP/TLS reachability check against an IP literal where applicable. This is a prefilter, not proof that the proxy protocol works.
2. **Protocol-level ping:** create a temporary sing-box instance with a loopback-only SOCKS inbound, a random port and per-instance authentication. The probe is routed through that instance, not through the system's default application traffic path.
3. **Download measurement:** only candidates that pass the previous stage are eligible for the optional throughput test. The configured payload size and test mode bound the work and data cost.
4. **Result persistence:** measurements are scored and saved for the active network key. Failure cooldowns prevent repeatedly spending radio, CPU and battery on a server that has just failed.

Probe execution is bounded by the chunk scheduler. The scheduler adapts concurrency to device resources and recent outcomes, pauses or backs off when the device is under pressure, and yields between chunks. This is a back-pressure design: a large subscription does not translate into thousands of simultaneously active native processes or sockets.

### Smart Connect versus Hunt Mode

These are intentionally different algorithms:

- **Smart Connect** is latency-to-first-usable-server oriented. It rechecks the previous known-good server first. If that fails, it ranks and speed-tests a small set of known candidates, then scans additional candidates in short time-boxed chunks. It can stop when a clearly better candidate emerges or a server meets the minimum usable-speed threshold.
- **Hunt Mode** is a deeper comparative search. It persists its round state and narrows a large candidate set through ping qualification, a speed-test shortlist and a final recheck of the strongest candidates. The default limits are configurable; the README feature summary describes the current defaults, not hard protocol limits.

This separation avoids making every ordinary connection wait for an exhaustive tournament while still providing a deliberate high-effort search mode.

### VPN lifecycle, routing and failover

The Android VpnService owns the TUN descriptor and the embedded sing-box instance. The connection manager sends commands and exposes a state snapshot; it does not itself implement packet forwarding. The service builds the TUN parameters, applies the split-tunnel plan, starts libbox and supervises the active instance.

The routing policy is assembled in SingBoxConfigBuilder. It includes the selected outbound, DNS strategy, IPv4/IPv6 behavior and direct/bypass rules. Per-app routing is represented as an explicit plan rather than being scattered across UI code. The service's health probe tests through the active tunnel, while physical-network availability is observed through Android connectivity APIs.

On a failed active connection, the failover policy selects another eligible candidate and replaces the proxy runtime while retaining the TUN boundary. If no candidate can be brought up, the design prefers a blocked connection over silently routing protected traffic outside the VPN. Android's own lockdown / “Block connections without VPN” remains a system-level control and is not claimed to be implemented by the application.

### Failure semantics and testability

- Coroutine cancellation is control flow: cancellable operations must rethrow CancellationException rather than converting it into a server failure.
- Offline state and physical-network changes are not proxy-quality measurements. The connectivity gate delays or retries work instead of poisoning a server's score.
- Libbox API assumptions are checked at the integration boundary by LibboxContract, so a mismatched native AAR fails with a diagnostic instead of failing later in the tunnel lifecycle.
- Policy-heavy components (scoring, selection, split-tunnel planning, failover, TUN reuse, parser normalization and hunt orchestration) have unit tests. Tests validate invariants and edge cases; they do not replace device testing against real Android VPN implementations and real carrier networks.

For implementation-level diagrams and the current refactor plan, see [docs/ARCHITECTURE.md](docs/ARCHITECTURE.md). For real-device validation, use [docs/DEVICE_TEST_CHECKLIST.md](docs/DEVICE_TEST_CHECKLIST.md).

## Supported protocols and transports

| | |
|---|---|
| **Protocols** | VLESS (including REALITY), VMess, Trojan, Shadowsocks |
| **Transports** | TCP, WebSocket, gRPC, HTTPUpgrade, HTTP/2 |
| **TLS** | uTLS fingerprint override (e.g. `chrome`, `firefox`) for REALITY/TLS servers; invalid certificates are rejected unless explicitly allowed in Settings |
| **Import** | Subscription URL (plain or base64 list) or pasted `vless://`, `vmess://`, `trojan://`, `ss://` links |

## Privacy and security

- The benchmark proxy is **not reachable by other apps**: loopback only, random port, random credentials. In VPN mode traffic uses a TUN inbound and no unauthenticated local proxy is exposed.
- `allowBackup` is off and every data domain is excluded from cloud backup and device transfer. Server lists, scores and preferences stay on the device.
- The diagnostics log redacts IPv4/IPv6 addresses, UUIDs and long tokens on write, is size-capped on disk and is never uploaded.
- The tunnel health probe only speaks through the tunnel; the physical network is queried through `ConnectivityManager` flags, never with the app's own requests, so it cannot leak your real IP.
- Network requests the app makes: the subscription URL you configured, connectivity checks against Google and Cloudflare endpoints, and `api.ipify.org` when you tap *Exit IP check*. Nothing else is sent.
- CI verifies the Gradle distribution against the checksum published by gradle.org and runs with a read-only token.

> [!WARNING]
> The default subscription is a **public, third-party list**. Its server operators can observe — and the list owner can alter — any traffic that is not end-to-end encrypted. Treat it as untrusted: stick to HTTPS sites, avoid logging in to sensitive accounts, and prefer your own subscription URL (Settings → Subscription URL).

The full threat model and known limits live in [`SECURITY.md`](SECURITY.md). Please report vulnerabilities privately through GitHub's **Report a vulnerability** button, not in public issues.

## Tech stack

| Area | Technology |
|---|---|
| Language | Kotlin 2.1.20, JDK 17 |
| UI | Jetpack Compose (BOM 2025.02.00), Material 3, Navigation Compose, Haze (blur) |
| Architecture | MVVM, Hilt 2.56.2, Kotlin coroutines / Flow 1.10.1 |
| Persistence | Room 2.7.1, DataStore Preferences 1.1.7 |
| Background work | WorkManager 2.10.5 |
| Networking | OkHttp 4.12.0, kotlinx.serialization 1.8.0 |
| Proxy core | [sing-box](https://github.com/SagerNet/sing-box) **v1.11.15** via `libbox.aar` (gomobile) |
| Build | Android Gradle Plugin 8.9.1, Gradle 8.11.1, KSP, compileSdk / targetSdk 36, minSdk 24 |
| Tests | JUnit 4, MockK, Turbine, Robolectric, coroutines-test |

Only the `arm64-v8a` ABI is packaged by default.

## Project structure

```
KestrelVPN/
├── app/
│   ├── src/main/java/com/kestrel/vpn/
│   │   ├── data/          # parser, subscription fetcher, Room (DAOs/entities), DataStore, repository
│   │   ├── domain/        # models, repository and ProxyCore interfaces
│   │   ├── engine/
│   │   │   ├── core/      # SingBoxConfigBuilder, SingBoxProxyCore, PlatformBridge, LibboxContract, DNS resolver
│   │   │   ├── probe/     # ProxyProbePipeline (stage 0 → ping → speed), connectivity gate, offline detector
│   │   │   ├── scheduler/ # ChunkedTestScheduler, adaptive concurrency, device resource monitor
│   │   │   ├── scoring/   # ServerScorer
│   │   │   ├── selection/ # ServerSelector, ServerChecker, SmartConnectEngine
│   │   │   └── hunt/      # HuntModeOrchestrator (3-round tournament)
│   │   ├── vpn/           # KestrelVpnService, tile service, health probe, failover and TUN-reuse policies
│   │   ├── ui/            # Compose screens: home, servers, settings, split tunnel, onboarding, privacy
│   │   └── di/            # Hilt modules
│   ├── src/test/          # 31 unit-test files
│   └── src/main/res/      # strings (en, fa), icons, network security config
├── scripts/               # build-libbox.sh, preflight.py, check_i18n.py, validate_subscription.py
├── docs/                  # ARCHITECTURE, RELEASING, DEVICE_TEST_CHECKLIST, config-repo workflow
└── .github/               # CI workflow, reusable Android setup action, Dependabot, templates
```

## Building from source

### Prerequisites

- JDK 17
- Android SDK (compileSdk 36) and NDK `27.2.12479018` (or the NDK your sing-box tag requires)
- Go 1.24+, `git`, `make`, `unzip` — only needed to build `libbox.aar`
- Python 3.12 — only needed for the helper scripts

### Steps

1. **Clone**

   ```bash
   git clone https://github.com/alirezaseza/KestrelVPN.git
   cd KestrelVPN
   ```

2. **Build the sing-box core.** The AAR is not committed (it is git-ignored), so build it once:

   ```bash
   export ANDROID_HOME=/path/to/Android/Sdk
   bash scripts/build-libbox.sh          # produces app/libs/libbox.aar
   ```

   The script clones SagerNet/sing-box at `SINGBOX_TAG` (default `v1.11.15`), runs `make lib_install lib_android`, copies the AAR into `app/libs/` and prints its SHA-256. Set `SINGBOX_COMMIT` and `LIBBOX_SHA256` to pin a verified build.

3. **Point Gradle at your SDK**

   ```bash
   cp local.properties.example local.properties    # then edit sdk.dir
   ```

4. **Build**

   ```bash
   ./gradlew assembleDebug                 # debug APK  → app/build/outputs/apk/debug/
   ./gradlew assembleRelease               # minified (R8) release, signed only if signing is configured
   ```

   For an x86_64 emulator, disable ABI splitting: `./gradlew assembleDebug -PdevEmulator=true`.

### Signing a release

Copy `keystore.properties.example` to `keystore.properties` (git-ignored) and fill in your keystore details, or provide the `RELEASE_STORE_FILE`, `RELEASE_STORE_PASSWORD`, `RELEASE_KEY_ALIAS` and `RELEASE_KEY_PASSWORD` environment variables. **Never commit a keystore or `keystore.properties`.**

## Configuration

| What | Where |
|---|---|
| Default subscription URL | `SubscriptionConfig.DEFAULT_SUBSCRIPTION_URL` in `data/remote/SubscriptionConfig.kt` — set it to your own list before publishing builds |
| Newest-first ordering of the list | `SubscriptionConfig.FILE_LISTS_NEWEST_FIRST` |
| Fetch limits and timeouts | `MAX_SUBSCRIPTION_BYTES`, `AUTO_REFRESH_MIN_INTERVAL_MS`, `*_TIMEOUT_SECONDS` in the same file |
| Subscription URL at runtime | Settings → Subscription URL (HTTPS only) |
| Version | `versionPatch` in `app/build.gradle.kts` (must match the newest `## vNN` entry in `CHANGES.md`) |
| sing-box version | `SINGBOX_TAG` in `scripts/build-libbox.sh` |

## Running the tests

Fast checks that need no Android SDK:

```bash
python3 scripts/preflight.py                         # static analysis, see below
python3 -m unittest discover -s scripts -p "test_*.py"
python3 scripts/check_i18n.py                        # en/fa strings stay in sync
```

Full suite:

```bash
./gradlew testDebugUnitTest lintDebug
```

`scripts/preflight.py` is a project-specific linter that runs first in CI. Besides bracket, package and import checks it enforces coroutine safety (no swallowed `CancellationException`, no `GlobalScope`, `runBlocking` or `!!` in production code), that every `R.string.*` exists, that the manifest exports only the launcher activity and the tile, that no production file exceeds 600 lines, and that `versionPatch` matches the changelog.

Pure logic (`FailoverPolicy`, `SplitTunnelPlan`, `TunnelHealthTracker`, `ServerScorer`, `PlatformBridge`, `TunReusePolicy`, the link parser and the sing-box config builder) lives in small classes covered by 180+ unit tests. Anything that changes the generated sing-box JSON or the TUN must also pass the manual [device test checklist](docs/DEVICE_TEST_CHECKLIST.md).

## Continuous integration

`.github/workflows/build.yml` runs on pushes to `main`, pull requests and manual dispatch:

| Job | What it does |
|---|---|
| **Static checks** | `preflight.py`, its self-test and the i18n check |
| **Unit tests, lint, debug APK** | `testDebugUnitTest`, `lintDebug`, `assembleDebug`; uploads test/lint reports and the debug APK |
| **Minified release build** | `assembleRelease` (R8 smoke test); signed when the `RELEASE_*` secrets are set |

A reusable action (`.github/actions/setup-android-build`) installs JDK 17, Go and the NDK, caches `libbox.aar`, and pins the Gradle distribution checksum fetched from gradle.org.

To get signed release APKs from CI, add the four `RELEASE_*` secrets under **Settings → Secrets and variables → Actions**.

## Publishing your own config repo

Dead and unsupported links make in-app benchmarking slower. Keep your subscription clean by running the validator before you publish it:

```bash
python3 scripts/validate_subscription.py raw.txt -o sub.txt
```

It keeps only links KestrelVPN can run (VLESS/VMess/Trojan/Shadowsocks over TCP, WS, gRPC, HTTPUpgrade or HTTP/2), removes duplicates and prints a report. To automate this on a schedule, copy [`docs/config-repo-workflow.yml`](docs/config-repo-workflow.yml) into your config repository as `.github/workflows/validate.yml`.

## Releasing

The short version — the full procedure is in [`docs/RELEASING.md`](docs/RELEASING.md):

1. `python3 scripts/preflight.py && python3 scripts/check_i18n.py` must be clean.
2. Bump `versionPatch` and add the matching `## vNN` entry to `CHANGES.md`.
3. Push and wait for CI to go green (static checks, tests, lint, debug **and** release builds).
4. Run the device checklist on Android 8, 11 and 14+, over Wi-Fi and two mobile operators.
5. Pin `SINGBOX_COMMIT` / `LIBBOX_SHA256` after a verified libbox build.
6. For Google Play: complete the VPN service and foreground-service (special use) declarations and the data-safety form; keep 16 KB page-size compatibility for native libraries.
7. Tag the commit `vNN` and attach the signed APK.

## Project status and known limits

KestrelVPN is **beta software**. The core logic is covered by unit tests and built by CI, but behaviour on real networks varies widely, so run the [device test checklist](docs/DEVICE_TEST_CHECKLIST.md) before distributing a build. Per-version history is in [`CHANGES.md`](CHANGES.md).

Known limits (details in [`SECURITY.md`](SECURITY.md)):

- The generated sing-box JSON uses fields deprecated in sing-box 1.12+ (`sniff`, `dns-out`, legacy DNS address). The build is therefore pinned to **v1.11.15**; migrate the config builder before bumping.
- Dead-core detection relies on the ~30 s tunnel health probe rather than a libbox callback.
- The stage-0 prefilter resolves proxy host names with the system resolver, which the ISP resolver can see.
- "Block connections without VPN" (lockdown) is enforced by Android, not by the app.
- Planned refactors: extract a `TunnelSupervisor` from `KestrelVpnService` and split `HuntModeOrchestrator` into per-round classes (see the refactor plan in the architecture doc).

## Contributing

Issues and pull requests are welcome. Please read [`CONTRIBUTING.md`](CONTRIBUTING.md) first. The essentials:

- Run the fast local checks above and `./gradlew testDebugUnitTest lintDebug` before opening a PR.
- Keep `values/` and `values-fa/` strings in sync.
- Never log IPs, UUIDs or links — use `DiagnosticsLog`, which redacts.
- New behaviour needs a unit test; changes to the sing-box JSON also need a test in `engine/core` and a device check.
- Bump `versionPatch` and add a changelog entry together.
- Don't paste full config links in bug reports — they contain credentials.

## License and acknowledgements

KestrelVPN is released under the **GNU General Public License v3.0** — see [`LICENSE`](LICENSE). The app bundles [sing-box](https://github.com/SagerNet/sing-box) (GPL-3.0-or-later with an additional clause forbidding derivative works from using the sing-box name or implying association with it without consent), which is why the project uses a compatible copyleft license.

Built with the help of sing-box / libbox, Jetpack Compose, Hilt, Room, OkHttp, kotlinx.serialization and [Haze](https://github.com/chrisbanes/haze).

> KestrelVPN is a client application only. It does not operate or endorse any proxy servers. You are responsible for using it in compliance with the laws that apply to you.
