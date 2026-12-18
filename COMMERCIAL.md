# PureShell — Commercial Stewardship

**Project:** PureShell • **Entity:** Digivas Connect (Pty) Ltd • **License:** Apache-2.0

---

## Stewardship Model — Infrastructure, Not Licensing

PureShell is **Apache-2.0 forever**. The core artifact on Maven Central is free, forever.

What sponsors fund is the **lab infrastructure** that produces PureShell:
- Tumbleweed proot lab (AArch39, VA_BITS=39)
- PureShell PTY/JNI bridge development
- MCP server development (PureShell, rish, device-control, request-router)
- CI/CD, storage, device lab, supervision
- Security patches, SBOMs, signed releases

---

## Stewardship Tiers

| Tier | Annual | Funds | Deliverables |
|------|--------|-------|--------------|
| **Community** | Free | — | Public releases, issues, docs, security advisories |
| **Infrastructure Supporter** | R120k–R180k/yr | Storage, CI, device lab | Priority CVE patches, signed SBOMs, direct Slack/email channel |
| **Infrastructure Partner** | R350k–R600k/yr | Device lab, CI runners, storage | Custom hardware validation, LTS branch, co-branded releases, priority feature requests |
| **Infrastructure Anchor** | R800k–R1.2M/yr | Full lab ops (salary + B&B + devices + cloud + storage) | Roadmap seat, custom hardware validation, quarterly sprint planning, dedicated engineer access |

**No dual-license trap.** Apache-2.0 core stays free forever. Retainers fund the **lab infrastructure** that produces the artifacts.

---

## Support & SLA

| Tier | Response Time | Patch Delivery | Channel |
|------|---------------|----------------|---------|
| Community | Best effort | Next release | GitHub Issues |
| Supporter | 2 business days | Next patch release | Slack + Email |
| Partner | 4 hours (business hours) | Hotfix within 24h | Dedicated Slack + Phone |
| Anchor | 1 hour (24/7) | Hotfix within 4h | Dedicated engineer + Phone |

**Security patches (CVEs):** All tiers receive patches within 72h of disclosure. Partner/Anchor receive hotfix builds within 24h.

---

## Deliverables by Tier

| Deliverable | Community | Supporter | Partner | Anchor |
|-------------|-----------|-----------|---------|--------|
| Maven Central releases | ✅ | ✅ | ✅ | ✅ |
| Security advisories | ✅ | ✅ | ✅ | ✅ |
| Signed SBOMs (SPDX) | ❌ | ✅ | ✅ | ✅ |
| Priority CVE patches | ❌ | ✅ | ✅ | ✅ |
| Direct support channel | ❌ | Slack | Dedicated Slack | Dedicated Engineer |
| Custom hardware validation | ❌ | ❌ | ✅ | ✅ |
| LTS branch (2yr) | ❌ | ❌ | ✅ | ✅ |
| Roadmap input | ❌ | ❌ | Advisory | Seat at table |
| Custom feature priority | ❌ | ❌ | ❌ | ✅ |
| Quarterly sprint planning | ❌ | ❌ | ❌ | ✅ |

---

## Contributor License Agreement (CLA)

All contributors (including Digivas Connect employees) must sign the CLA before merging:

> **Digivas Connect Contributor License Agreement v1.0**
>
> By contributing to PureShell, you grant Digivas Connect (Pty) Ltd a perpetual, worldwide, non-exclusive, royalty-free, irrevocable license to use, modify, sublicense, and distribute your contributions under the Apache-2.0 license.
>
> You represent that you have the right to grant this license and that your contributions are your original work.
>
> This CLA does not transfer copyright ownership — you retain copyright to your contributions.

**CLA Bot:** Enforced via GitHub Actions on all PRs. Corporate contributors must have corporate CLA on file.

---

## Security Policy

- **Supported versions:** Current release + previous release (2 versions)
- **CVE disclosure:** Email security@digivas.io (PGP key on digivas.io/security)
- **Patch timeline:** 72h for all tiers, 24h hotfix for Partner/Anchor
- **SBOMs:** SPDX 2.3 format, signed, delivered to Supporter+ tiers

---

## Contact

**Commercial inquiries:** commercial@digivas.io  
**Security:** security@digivas.io  
**General:** hello@digivas.io

**Digivas Connect (Pty) Ltd** — CIPC registered • Apache-2.0 • Maven Central • digivas.io
