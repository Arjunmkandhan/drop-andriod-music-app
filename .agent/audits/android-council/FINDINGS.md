# Canonical Findings — android-council-20261130-001

See `ANDROID_COUNCIL_REPORT.md` for the full required finding schema, evidence, trigger chains, trade-offs, verification plan and sources.

| ID | Severity | Confidence | Status | Summary | Verdict |
|---|---|---|---|---|---|
| REL-001 | Critical | High | Confirmed configuration defect | Gradle wrapper distributionUrl is a local Windows file URI | Adopt now |
| DATA-001 | High | High | Confirmed implementation hazard | Single-stream downloads write directly to final path; partial file may survive failure | Adopt now |
| OSWEB-001 | High | High | Platform constraint confirmed; app recovery unverified | targetSdk 36 dataSync foreground work is quota-sensitive on API 35/36 | Adopt with guardrails |
| SEC-002 | High (Play) | High | Manifest/policy confirmed; Play decision unknown | MANAGE_EXTERNAL_STORAGE requires distribution/eligibility decision | Investigate now |
| QA-001 | High | High | Confirmed inventory gap | Highest-risk media/service/storage flows lack tests | Adopt now |
| DATA-003 | High provisional | High | Strongly inferred, not reproduced | Partial audio/video grants may make inaccessible type rows appear stale | Verify before final severity |
| ARCH-001 | Medium | Medium | Potential risk | Activity-owned MediaController reconnect lifecycle needs validation | Investigate |
| DATA-002 | Medium | High | Confirmed process gap | Room schema version 1, exportSchema false; future migrations unprepared | Adopt with guardrails |
| SEC-003 | Medium | Medium | Potential policy gap | Backup enabled with template/default rules and no data-class policy | Adopt with guardrails |
| PERF-001 | Medium | Medium | Static performance hypothesis | Full-tree scanner materializes broad collections | Measure first |
| ARCH-002 | Low–Medium | Medium | Potential risk | DAO reorder contract does not enforce complete membership permutation | Defer/watch |

## Finding quality notes

- No runtime measurements or build/test results are asserted.
- DATA-003 requires a targeted reproduction: perform a complete scan, revoke only one media permission, scan again, and inspect rows of the denied media type.
- Severity distinguishes release blockers from risks whose reachability or target distribution is conditional.
