# Disagreements and Unresolved Items — android-council-20261130-001

1. **DATA-003 severity is provisional.** Static code suggests the scanner's filtered discovery set may be compared against all existing media rows, causing denied media types to be deleted from Room. This needs reproduction with partial permissions. Preserve this as a high-priority verification question, not a reproduced defect.
2. **WorkManager versus UIDT.** WorkManager remains preferable for interruptible/deferred work. Android's UIDT mechanism is more appropriate only when the user explicitly initiates a long transfer and interruption is materially harmful. No blanket migration recommendation.
3. **All-files access.** The app's broad media-library functionality may justify the permission under some distribution policies; Google Play approval is not established. Distribution channel is unknown.
4. **PlayerController ownership.** Activity ownership is a potential lifecycle concern, but the MediaSessionService architecture itself is appropriate. Do not refactor absent a failing lifecycle test.
5. **Single module.** No evidence justifies a pre-release multi-module rewrite. Retain for v1 stabilization.
6. **Static versus runtime claims.** No build, tests, device checks, performance measurements, or signing validation were performed; corresponding domains remain unverified.
