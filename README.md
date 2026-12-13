# NETRADAR

A native Android network-intelligence app built with Kotlin and Jetpack Compose.

## Current implementation

- Device connectivity state using Android's validated-network capabilities.
- Persistent local event log for network changes and internet loss/restoration.
- Optional foreground monitoring service with a persistent notification, two-minute multi-destination quality checks and a separate switch for event alerts (disconnect, reconnect, quality degradation and recovery); only state transitions are saved to the local event log.
- Multi-destination HTTPS reachability diagnostics.
- Country-level public outage events and ASN-level operator-network alerts from IODA (Iran is the initial region).
- Offline regional outage map built from simplified Natural Earth country boundaries.
- Native M-Lab NDT7 download/upload testing, nearest-server discovery, server-side upload measurement, TCP RTT samples and local result history.
- Per-direction transfer cap of 250 MB to reduce unexpected mobile-data usage.
- Local SQLite history, transfer-volume accounting and a custom performance trend chart.
- Real-time download/upload throughput chart during NDT7 runs, with within-test speed-variation estimates.
- Settings for clearing local records and revoking M-Lab measurement consent.
- Dark navy/cyan visual system and custom speedometer.

## Privacy notes

- Speed tests use Measurement Lab (M-Lab). M-Lab collects the public IP address, test timestamp and technical measurement data, and publishes test data publicly and indefinitely. NETRADAR asks for explicit consent before the first NDT7 test. See https://www.measurementlab.net/privacy/.
- Device history and network events are stored locally by NETRADAR.
- IODA and diagnostic probe requests use HTTPS; the destination services can observe the public IP used for each request.
- Public outage data is informational and country/ASN-level; it is not a city-level live outage map. An empty feed or unavailable source must not be interpreted as proof that the network is healthy.
- Manual connectivity diagnostics send small HTTPS requests to Cloudflare, Google and Quad9; those services can observe the device public IP address.

## Technology

- Kotlin, Android SDK 36, Jetpack Compose
- Android ConnectivityManager / NetworkCallback
- SQLite via SQLiteOpenHelper
- OkHttp + Gson for NDT7 Locate/WebSocket protocol
- IODA public outage API

## Project documentation

- [Architecture and data flows](docs/ARCHITECTURE.md)
- [Device QA checklist](docs/QA_CHECKLIST.md)

## Quality assurance

The device acceptance checklist is in [`docs/QA_CHECKLIST.md`](docs/QA_CHECKLIST.md). Items remain unchecked until they are actually executed.

## Build status

The source implementation is in progress. A verified Android build and device test have not yet been completed. GitHub Actions and APK release workflows are intentionally deferred until implementation, integration and manual verification are complete.

## Data attribution

- Outage events and network alerts: IODA, Georgia Tech.
- Regional country boundaries: Natural Earth (public-domain geographic data).

## Third-party code

Adapted portions of the M-Lab Android NDT7 client are included under Apache License 2.0. See [THIRD_PARTY_NOTICES.md](THIRD_PARTY_NOTICES.md) and [the included license](THIRD_PARTY_LICENSES/M-LAB-NDT7-ANDROID-LICENSE.txt).
