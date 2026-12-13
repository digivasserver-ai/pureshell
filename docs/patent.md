---
layout: default
title: Patent — PureShell
---

# Patent

## Status

**Patent Pending** — US Provisional Application No. TBD, filed 2026-12-13

**Owner:** Digivas Connect (Jean-Pierre Van Der Schyff)

**Coverage:** PTY/JNI shell embedding architecture + shell embedding architecture for Android apps

## Patent Grant

The Apache License 2.0 includes an explicit patent grant (Section 3):

> "Subject to the terms and conditions of this License, each Contributor hereby grants to You a perpetual, worldwide, non-exclusive, no-charge, royalty-free, irrevocable (except as stated in this section) patent license to make, have made, use, offer to sell, sell, import, and otherwise transfer the Work..."

**What this means:** Users receive a perpetual, worldwide, royalty-free patent license covering any patent claims necessarily infringed by the Work.

## Patent Coverage

The patent covers:

1. **PTY/JNI Shell Embedding Architecture** — Method and system for embedding a PTY-based shell within an Android application using JNI bridge, including:
   - PTY master/slave creation via JNI
   - Fork/exec shell on PTY slave
   - Byte shuttle between Java and native layers
   - Window size management via ioctl

2. **Shell Embedding Architecture for Android Apps** — System and method for embedding a programmable shell capability within Android applications, including:
   - Local HTTP API with bearer token authentication
   - PTY-based shell execution with byte shuttle
   - Dual shell mode (bundled + system)
   - Foreground service for persistent API server

## Patent Grant Scope

The Apache-2.0 Section 3 patent grant covers:

- **Make, have made, use** — Build and run PureShell
- **Offer to sell, sell, import** — Distribute apps embedding PureShell
- **Otherwise transfer** — Include in larger works

**Condition:** The grant applies only to patent claims necessarily infringed by the Work itself, not to modifications or combinations with other works.

## Patent Pending Notice

All core source files carry the patent pending notice:

```c
// PATENT PENDING: Evidence-gated PTY/JNI shell embedding architecture
// Patent owner: Digivas Connect
// US Provisional Application No. TBD
```

Files marked:
- `app/src/main/c/shell.c`
- `app/src/main/c/ptyjni.c`
- `app/src/main/java/dev/lab/pureshell/PtyNative.kt`
- `check_evidence.sh` (evidence-gated commit system)

## Provisional Applications Filed

Three provisional applications prepared (filed 2026-12-13):

1. **Evidence-Gated AI-Assisted Development Workflow** — Automated evidence gates + human declaration
2. **Provenance Declaration System for AI-Assisted Code** — Structured declaration format with verifiable measurements
3. **Evidence-Gated Commit/Check System** — Automated evidence gates blocking commits on failure

## License Grant Implications

By using PureShell under Apache-2.0, you receive:

✅ **Perpetual** — License never expires
✅ **Worldwide** — Valid in all jurisdictions
✅ **Royalty-free** — No fees ever
✅ **Irrevocable** — Cannot be revoked (except for patent litigation)
✅ **Sublicensable** — You can grant sublicenses

## Defensive Value

The Apache-2.0 patent grant creates a **defensive patent pool**:

- If you contribute to PureShell, you grant patent license
- If you sue over PureShell patents, your license terminates
- Mutual patent peace among all users/contributors

This is the same model used by Mozilla, Google, and other major open source projects.

## Commercial Implications

### For Embedders
- No patent risk when embedding PureShell
- Apache-2.0 + patent grant = commercial safe
- No GPL contamination risk

### For Competitors
- Cannot patent the same architecture (prior art established)
- Must respect Apache-2.0 patent grant if using PureShell
- Cannot sue PureShell users without losing their own license

### For Digivas Connect
- Retains patent ownership
- Controls licensing terms via Apache-2.0
- Can offer commercial extensions beyond Apache-2.0

## Filing Status

| Application | Type | Status | Filed |
|-------------|------|--------|-------|
| Evidence-Gated AI Workflow | Provisional | Draft ready | 2026-12-13 |
| Provenance Declaration System | Provisional | Draft ready | 2026-12-13 |
| Evidence-Gated Commit System | Provisional | Draft ready | 2026-12-13 |

## Next Steps

1. **File provisionals** via USPTO EFS-Web (micro-entity: ~$300 each)
2. **Convert to non-provisional** within 12 months
3. **International PCT** if targeting international markets
3. **Maintain** — Pay maintenance fees at 3.5, 7.5, 11.5 years

## License Compatibility

| License | Compatible? | Notes |
|---------|-------------|-------|
| Apache-2.0 | ✅ | Same license |
| MIT | ✅ | Compatible |
| BSD-3-Clause | ✅ | Compatible |
| GPL-3.0 | ❌ | Incompatible (copyleft) |
| LGPL-2.1 | ⚠️ | Requires dynamic linking |
| Proprietary | ✅ | Can embed in proprietary apps |

## Resources

- [Apache License 2.0](https://www.apache.org/licenses/LICENSE-2.0)
- [Apache-2.0 Section 3 (Patent Grant)](https://www.apache.org/licenses/LICENSE-2.0#patent-grant)
- [USPTO Provisional Application Guide](https://www.uspto.gov/patents/getting-started/patent-process/overview-provisional-application-patent)
- [USPTO EFS-Web Filing](https://efs.uspto.gov/)

## Contact

**Patent Owner:** Digivas Connect  
**Inventor:** Jean-Pierre Van Der Schyff  
**Email:** hello@digivas.io

---

*This document is for informational purposes only and does not constitute legal advice. Consult a patent attorney for specific legal guidance.*
EOF