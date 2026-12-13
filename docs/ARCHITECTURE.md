# NETRADAR architecture

## Application layers

- `ui/`: Jetpack Compose screens, navigation, visual components and theme.
- `data/`: network connectivity state, diagnostic probes, IODA parsing, NDT7 measurement orchestration, SQLite stores and deterministic analysis.
- `NetworkMonitoringService`: opt-in foreground service for periodic quality checks and persistent notification.
- `net/measurementlab/ndt7/android/`: the adapted M-Lab NDT7 Android client implementation.

## Main data flows

### Speed test

1. The user explicitly accepts M-Lab's public-data terms.
2. NETRADAR calls M-Lab Locate and selects the nearest returned candidate with both NDT7 endpoints.
3. NDT7 performs download and upload tests with a 250 MB payload cap per direction.
4. Progress callbacks are throttled and converted to interval-throughput samples for the live chart.
5. Final download throughput uses client application measurements. Upload prefers the server-side application measurement and clearly falls back to a client estimate if that server metric is missing.
6. TCP RTT samples are used for baseline/loaded latency and jitter estimates. TCP retransmission ratio is displayed separately and is not labeled packet loss.
7. The result and application payload volume are stored locally in SQLite.

### Network monitoring

1. `NetradarApplication` owns one shared `NetworkMonitor` instance.
2. Android `ConnectivityManager` callbacks update a `StateFlow`; the shared `NetworkMonitor` records connectivity, internet-validation and network-type transitions once in the local event log.
3. When the user enables monitoring, the foreground service emits optional transition alerts and performs three HTTPS destination checks every two minutes. It does not write connectivity transitions again, avoiding duplicate event rows.
4. `NetworkQualityAnalyzer` classifies only the observed destination responses; it does not claim that a single device proves a nationwide outage.
5. Only quality-state transitions from periodic checks are additionally written to the local event log.

### Public outage intelligence

- IODA country-level events and ASN-level alerts are fetched over HTTPS.
- The map uses bundled regional boundaries and remains available offline.
- IODA event status is shown as ongoing, ended or unknown; missing end times are not assumed to mean an active incident.
- Partial source failures are shown as incomplete data, not as a healthy network.

## Storage and retention

- Speed tests: local SQLite, latest 1,000 records.
- Network events: local SQLite, latest 2,000 records.
- No account system or NETRADAR backend is required.
- Clearing records is available in Settings.

## External data and privacy

- M-Lab NDT7 test data can include the public IP address, test time and technical measurements; the test requires explicit consent.
- IODA and diagnostic probe destinations can observe the public IP used for each HTTPS request.
- Background destination checks are opt-in and require a persistent notification.
- Revoking M-Lab consent prevents future tests; it does not delete previously submitted public records.

## Verification boundary

The deterministic network-quality and speed-result calculations have standalone checks. Android UI, device lifecycle, external service reachability and APK installation remain unverified until a clean Android build and device acceptance run are completed. See [QA_CHECKLIST.md](QA_CHECKLIST.md).
