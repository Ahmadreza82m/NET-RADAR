# NETRADAR QA checklist

This checklist is the acceptance plan for the first installable release. Items are not marked as passed until they are executed on a device or by an automated test.

## Automated unit tests

- [ ] Network quality classifier: healthy, slow, failed, even-sized, empty, negative-latency and extreme-value samples.
- [ ] Connectivity event classifier: connected, disconnected, internet validation lost/restored, transport changes, unchanged state and simultaneous transitions.
- [ ] Speed result calculations: loaded latency and bufferbloat deltas.
- [ ] HTTP probe classification: reachable 2xx–4xx, server-error 5xx, invalid status codes and slow responses.
- [ ] IODA event parser: supported envelopes, malformed/unknown schemas, clipped and invalid event intervals.
- [ ] ASN alert percentage calculations: negative, non-finite and extreme numeric inputs.
- [ ] History metric sanitizer: finite measurements, -1 unavailable sentinel, invalid values and percentage bounds.
- [ ] Android instrumentation migration test upgrades each supported speed-history schema version (v1–v6) while preserving existing rows and defaults.
- [ ] Android instrumentation smoke tests: dashboard, speed-test, network-center, history and settings navigation.
- [ ] History retention limits and deterministic ordering when test timestamps match.
- [ ] History save plus retention cleanup is atomic when an insert or cleanup fails.
- [ ] Network-event insert plus retention cleanup is atomic when an insert or cleanup fails.
- [ ] History trend chart skips invalid or unavailable speed samples and breaks the line across missing values instead of plotting them as zero.
- [ ] Combined data-volume display shows unavailable for negative or overflowing byte totals instead of silently clamping or wrapping.

## Device and UI

Target device for first acceptance: Samsung Galaxy A24, Android 16, 8 GB RAM.

- [ ] Fresh install and first launch.
- [ ] Adaptive launcher icon, splash screen, RTL layout and system-bar insets.
- [ ] Five-tab navigation and animated transitions.
- [ ] Dashboard on Wi-Fi, mobile data, captive portal and offline states.
- [ ] Small-screen text wrapping and scrolling on every page.
- [ ] Speed-test gauge, live chart, result cards and history trend chart.

## Speed test

- [ ] NDT7 summary math: invalid sample filtering, overflow-safe median, bounded speed variation, and microsecond-based interval throughput calculations.
- [ ] M-Lab Locate API success and failure states.
- [ ] Explicit privacy consent before first NDT7 test.
- [ ] Download and upload measurements and selected server metadata.
- [ ] Upload server-side AppInfo metric; client estimate fallback clearly labeled.
- [ ] RTT, jitter, loaded latency, retransmission ratio and within-test variation.
- [ ] Download/upload payload volume and 250 MB per-direction cap.
- [ ] Cancel during locate, download and upload without leaving sockets or jobs active.
- [ ] Leaving the speed-test page cancels the active NDT7 coroutine and transfer; returning does not show stale progress or a stale result.
- [ ] Repeated start/stop and timeout paths release the NDT7 run lock exactly once; a cancelled run cannot unlock a newer run.
- [ ] NDT7 run lock remains held until both asynchronous WebSocket transfers finish, not merely until transfer-launch tasks exit.
- [ ] Cancelled or timed-out NDT7 runs ignore late SDK callbacks and do not publish stale progress.
- [ ] Locate, transfer-task, and WebSocket failures reach the UI instead of waiting for the outer timeout.
- [ ] No false zero values when measurements are unavailable.
- [ ] Results saved once and shown in dashboard/history.

## Network and outage center

- [ ] Connectivity changes: Wi-Fi, mobile data, airplane mode and offline.
- [ ] Connectivity and internet-validation transitions are persisted once in the local event timeline.
- [ ] Queued network transitions are flushed to local storage when the monitor shuts down.
- [ ] Three-destination diagnostics with reachable, slow, unreachable and server-error outcomes.
- [ ] HTTP probe classification: 2xx–4xx means endpoint reachable, 5xx means server error, and non-final/invalid status codes are not treated as success.
- [ ] IODA country event and ASN alert success, empty and failure states.
- [ ] ASN alert drop percentages handle invalid, negative and extreme numeric values without overflow.
- [ ] IODA rejects unknown response envelopes instead of misreporting them as empty feeds.
- [ ] IODA filters incomplete records with missing entity codes or invalid event timestamps, and discards events whose end is not after their start.
- [ ] IODA event location fallback uses the requested country code and never labels a non-default country as Iran.
- [ ] IODA event parser tests cover clipped ends (including supplied duration), confirmed ends, missing end times, missing/wrong entities and the 31-day duration cap.
- [ ] IODA response parser unit tests cover raw arrays, supported envelopes, empty arrays, null error fields, malformed JSON, wrong collection types, empty bodies, API errors and unknown schemas.
- [ ] IODA data refreshes without overlapping requests and displays partial source failures honestly.
- [ ] Regional map remains available offline and labels incomplete public data honestly.
- [ ] Local diagnosis does not claim a nationwide outage from one device's probes.
- [ ] Event timeline records transitions once, keeps deterministic ordering for equal timestamps and respects the retention limit.
- [ ] Repeated foreground/resume refreshes do not launch overlapping local-history reads.
- [ ] Leaving the network-center page cancels its diagnostics, public-feed and history-refresh jobs; returning starts cleanly without duplicate work.

## Background monitoring and privacy

- [ ] Notification permission granted and denied.
- [ ] Start/stop monitoring from the app and notification action.
- [ ] Foreground notification remains accurate through network changes.
- [ ] Separate event-alert switch enables and disables disconnect, reconnect, degradation and recovery notifications.
- [ ] Notification channels behave correctly when Android notification permission is revoked or disabled.
- [ ] Two-minute quality checks record only state transitions.
- [ ] Monitoring stops cleanly and does not restart after explicit stop.
- [ ] M-Lab consent can be revoked.
- [ ] Clear speed history and network events.
- [ ] External services and public-IP visibility are disclosed.

## Release gate

- [ ] Gradle build succeeds from a clean checkout.
- [ ] Unit tests pass.
- [ ] APK installs and launches on the target device.
- [ ] No crash during the acceptance scenarios above.
- [ ] Final APK checksum and version recorded.
- [ ] Only after these checks: add the GitHub Actions release workflow.
