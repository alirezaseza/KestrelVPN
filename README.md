<div align="center">

# KestrelVPN

**Android VPN client with staged proxy discovery, network-aware benchmarking and an embedded sing-box data plane.**

[![Build](https://github.com/alirezaseza/KestrelVPN/actions/workflows/build.yml/badge.svg)](https://github.com/alirezaseza/KestrelVPN/actions/workflows/build.yml)
![Android](https://img.shields.io/badge/Android-7.0%2B%20(API%2024)-3DDC84?logo=android&logoColor=white)
![Kotlin](https://img.shields.io/badge/Kotlin-2.1.20-7F52FF?logo=kotlin&logoColor=white)
![Compose](https://img.shields.io/badge/Jetpack%20Compose-Material%203-4285F4?logo=jetpackcompose&logoColor=white)
![sing-box](https://img.shields.io/badge/sing--box-v1.11.15-orange)
![License](https://img.shields.io/badge/license-GPL--3.0-blue)

English · [فارسی](README.fa.md)

</div>

---

## Contents

- [System overview](#system-overview)
- [Architecture](#architecture)
- [Server discovery and ranking](#server-discovery-and-ranking)
- [VPN runtime and routing](#vpn-runtime-and-routing)
- [Network and failure semantics](#network-and-failure-semantics)
- [Security and privacy](#security-and-privacy)
- [Technology stack](#technology-stack)
- [Repository map](#repository-map)
- [Build from source](#build-from-source)
- [Tests and validation](#tests-and-validation)
- [Configuration and operation](#configuration-and-operation)
- [Known boundaries](#known-boundaries)

## System overview

KestrelVPN separates **finding a usable proxy** from **operating a VPN tunnel**. The discovery subsystem imports subscription links, normalizes configurations, measures candidates and persists network-scoped quality data. The connection subsystem selects a candidate, translates it into a sing-box runtime configuration and owns the Android VpnService / TUN lifecycle.

The application uses staged evaluation. Cheap reachability checks reduce the candidate set before protocol-level probing and optional throughput tests. Ordinary Smart Connect prioritizes time-to-first-usable-server; Hunt Mode performs a deeper, resumable tournament.

## Architecture

### Runtime topology

```mermaid
flowchart TB
    UI["Jetpack Compose screens"] --> VM["ViewModels"]
    VM --> APP["Application orchestration"]
    APP --> REPO["ConfigRepository"]
    REPO --> DB[("Room")]
    REPO --> FETCH["SubscriptionFetcher"]
    FETCH --> PARSE["ProxyLinkParser"]
    PARSE --> NORM["ConfigNormalizer"]
    APP --> SCHED["ChunkedTestScheduler"]
    SCHED --> PROBE["ProxyProbePipeline"]
    PROBE --> CORE["SingBoxProxyCore"]
    CORE --> LIB["libbox / sing-box"]
    PROBE --> SCORE["ServerScorer"]
    SCORE --> DB
    APP --> SELECT["ServerSelector / SmartConnectEngine"]
    SELECT --> SERVICE["KestrelVpnService"]
    SERVICE --> BUILDER["SingBoxConfigBuilder"]
    BUILDER --> LIB
    SERVICE --> TUN["Android TUN interface"]
```

### Responsibility boundaries

| Layer | Main implementation | Contract |
|---|---|---|
| Presentation | Compose screens, HomeViewModel, ServerListViewModel, SettingsViewModel | Convert user interaction into state and application commands. |
| Application | SmartConnectEngine, HuntModeOrchestrator, ChunkedTestScheduler | Coordinate discovery, scheduling, selection, progress and cancellation. |
| Domain | ProxyConfig, TestResult, ConnectionState, repository/core interfaces | Keep policy independent of Android UI and native libbox APIs. |
| Data | SubscriptionFetcher, parser/normalizer, Room DAOs, DataStore | Ingest links, create canonical records and persist measurements/preferences. |
| Probe runtime | ProxyProbePipeline, SingBoxProxyCore, ProbeProtector | Run isolated, temporary measurements through a local proxy instance. |
| VPN runtime | KestrelVpnService, VpnConnectionManager, health/failover classes | Own the TUN descriptor, active proxy instance, lifecycle and recovery. |
| Platform adapter | PlatformBridge, PlatformNetwork, LibboxContract | Translate Android callbacks into the native core contract. |

Hilt constructs the dependency graph. Kotlin coroutines and Flow carry asynchronous work and observable state. Room stores configurations, test results and resumable hunt state. DataStore stores user preferences.

### Import-to-connection sequence

```mermaid
sequenceDiagram
    participant U as User
    participant F as SubscriptionFetcher
    participant P as Parser / Normalizer
    participant R as Repository
    participant S as Scheduler
    participant Q as ProbePipeline
    participant C as Scorer
    participant V as VPN service
    U->>F: Import subscription
    F->>P: Downloaded text
    P->>R: Canonical configurations
    R->>R: Upsert into Room
    U->>S: Smart Connect / Hunt
    S->>Q: Bounded candidate batch
    Q->>Q: Preflight → proxy ping → optional speed
    Q->>C: Measurement evidence
    C->>R: Network-scoped result
    S->>V: Selected configuration
    V->>V: Build TUN and sing-box runtime
```

## Server discovery and ranking

### Import and identity

Subscription text is fetched over HTTPS and passed through defensive parsing. The parser supports VLESS, VMess, Trojan and Shadowsocks. ConfigNormalizer creates a canonical identity so equivalent link representations do not create duplicate logical endpoints. Display aliases remain separate from endpoint identity.

Measurements are associated with both a canonical configuration key and a physical-network key. A result measured on Wi-Fi is not treated as a reliable measurement for a mobile network.

### Probe pipeline

| Stage | Operation | Evidence |
|---|---|---|
| 0 — preflight | Resolve endpoint and perform TCP/TLS reachability checks where applicable | Endpoint may accept a connection; this does not prove proxy protocol validity. |
| 1 — protocol probe | Launch temporary sing-box and route a request through a loopback SOCKS inbound | The configured proxy can carry the probe request. |
| 2 — throughput | Download a bounded payload through candidates that passed earlier stages | Point-in-time throughput estimate for the active network. |
| 3 — scoring | Combine latency, jitter, speed and reliability history | Comparable ranking signal for selection. |

Temporary probe instances use loopback binding, random ports and per-instance credentials. The scheduler bounds concurrent work and yields between chunks.

### Scoring model

| Signal | Weight |
|---|---:|
| Latency | 40% |
| Download speed | 35% |
| Reliability EMA | 15% |
| Jitter | 10% |

The scorer produces a 0–100 score and quality tier. Missing speed data is distinct from measured zero throughput. Failed candidates enter escalating cooldown periods; successful results have a freshness window.

### Smart Connect and Hunt Mode

**Smart Connect** is optimized for a quick connection. It checks a previous known-good candidate, evaluates a small ranked set and expands the search in bounded chunks when needed.

**Hunt Mode** performs a deeper comparative search. Its default tournament is:

1. Ping-test up to 10,000 candidates.
2. Speed-test up to 40 survivors.
3. Recheck up to five finalists and repeat measurements where configured.

Limits are configurable. Hunt progress is persisted per network so an interrupted run can resume.

## VPN runtime and routing

Android VpnService owns the TUN file descriptor and active sing-box instance. VpnConnectionManager exposes connection commands/state; SingBoxConfigBuilder creates the runtime configuration; LibboxContract checks assumptions at the native integration boundary.

Routing combines the selected outbound, DNS policy, IP-family behavior and split-tunnel rules. Per-app routing is represented as a plan and applied when the TUN interface is built.

```mermaid
flowchart LR
    APP["Android applications"] --> TUN["VpnService / TUN"]
    TUN --> ROUTE["sing-box routing"]
    ROUTE --> PROXY["Selected proxy outbound"]
    ROUTE --> DIRECT["Direct / bypass rules"]
    PROXY --> NET["Remote proxy"]
    DIRECT --> NET
```

The service supervises tunnel health using requests that traverse the active tunnel. When the active proxy fails, failover selects another eligible candidate and replaces the proxy runtime while preserving the TUN boundary. If no replacement can be established, the application prefers a blocked connection over silently sending protected traffic outside the VPN. Android system lockdown remains a separate OS-level control.

## Network and failure semantics

- A physical network transition invalidates assumptions made by an in-flight probe.
- Offline state is not recorded as a proxy failure. The connectivity gate waits or retries.
- Coroutine cancellation is control flow and must not become a failed-server measurement.
- Probe concurrency is adaptive and bounded by scheduler/device-resource policy.
- LibboxContract checks expected native API behavior before the VPN lifecycle depends on it.
- Tunnel health and physical-network availability are separate signals.

## Security and privacy

- Temporary benchmark SOCKS listeners bind to loopback and use random credentials.
- The VPN runtime uses the Android TUN boundary; the app does not expose an unauthenticated LAN proxy.
- Application backup is disabled for private application state; diagnostics redact addresses and credentials.
- The health probe is routed through the tunnel. Physical network state is read through Android connectivity APIs.
- The configured subscription source and public proxy operators are external trust boundaries. Public proxy infrastructure should be treated as untrusted.

See [SECURITY.md](SECURITY.md) for the threat model and [docs/DEVICE_TEST_CHECKLIST.md](docs/DEVICE_TEST_CHECKLIST.md) for device-level validation.

## Technology stack

| Area | Technology |
|---|---|
| Language/runtime | Kotlin 2.1.20, JDK 17 |
| UI | Jetpack Compose, Material 3, Navigation Compose |
| Dependency injection | Hilt |
| Async state | Kotlin coroutines and Flow |
| Persistence | Room, DataStore Preferences |
| Background work | WorkManager |
| HTTP | OkHttp, kotlinx.serialization |
| Proxy runtime | sing-box v1.11.15 through libbox.aar |
| Build | Android Gradle Plugin 8.9.1, Gradle 8.11.1, KSP |
| Platform | minSdk 24, compileSdk/targetSdk 36 |
| Native build | Go, Android NDK |
| Tests | JUnit, MockK, Turbine, Robolectric, coroutines-test |

The default packaged ABI is arm64-v8a.

## Repository map

```text
KestrelVPN/
├── app/src/main/java/com/kestrel/vpn/
│   ├── data/          # import, parsing, normalization, Room, DataStore
│   ├── domain/        # domain models and interfaces
│   ├── engine/
│   │   ├── core/      # sing-box config, libbox and platform adapters
│   │   ├── probe/     # staged proxy measurement and connectivity gate
│   │   ├── scheduler/ # chunking and adaptive concurrency
│   │   ├── scoring/   # ranking model
│   │   ├── selection/ # Smart Connect and server selection
│   │   └── hunt/      # resumable tournament
│   ├── vpn/           # VpnService, TUN, health and failover
│   ├── ui/            # Compose screens and ViewModels
│   └── di/            # Hilt modules
├── app/src/test/      # JVM/unit tests
├── scripts/           # libbox build and validation helpers
├── docs/              # architecture, release and device-test docs
└── .github/           # CI, issue templates and automation
```

## Build from source

### Requirements

- JDK 17
- Android SDK with API 36 platform/build tools
- Android NDK 27.2.12479018
- Go 1.24+, Git, Make and Unzip to build the native sing-box library
- Python 3.12 for repository helper scripts

```bash
git clone https://github.com/alirezaseza/KestrelVPN.git
cd KestrelVPN
export ANDROID_HOME="$HOME/Android/Sdk"
bash scripts/build-libbox.sh
./gradlew assembleDebug
```

libbox.aar is generated locally and is not committed. Configure release signing locally; do not commit signing keys or credentials.

## Tests and validation

```bash
./gradlew test
python scripts/test_preflight.py
python scripts/preflight.py
python scripts/check_i18n.py
```

JVM tests cover parsing/normalization, repository behavior, scoring, scheduling, selection, hunt orchestration, configuration building, failover and related invariants. They do not replace testing on physical Android devices, carrier networks and actual VPN lifecycle transitions.

For device validation, follow [DEVICE_TEST_CHECKLIST.md](docs/DEVICE_TEST_CHECKLIST.md). CI configuration is in [.github/workflows/build.yml](.github/workflows/build.yml).

## Configuration and operation

- Import a subscription URL or paste supported share links through the application.
- Configure test intensity, speed-test behavior, network-specific defaults and split-tunnel policy in Settings.
- Use Smart Connect for normal connection flow and Hunt Mode for a deeper server tournament.
- The quick-settings tile and persistent VPN notification expose connection controls.
- Use the redacted diagnostics export when reporting issues.

## Known boundaries

- The default build targets arm64-v8a.
- Benchmark results describe the network path at measurement time and can change with congestion, routing and endpoint availability.
- Device-specific VPN behavior must be validated on real Android versions and network providers.
- The supported URI and transport matrix is constrained by the parser and bundled sing-box version.

## Contributing

1. Open an issue describing the behavior or proposed change.
2. Keep domain policy independent from Android UI and libbox-specific code.
3. Add or update tests for parser, scheduler, scoring and lifecycle invariants.
4. Run the test and preflight commands before submitting a pull request.

See [CONTRIBUTING.md](CONTRIBUTING.md).

## License

KestrelVPN is distributed under the GNU General Public License v3.0. See [LICENSE](LICENSE).
