# Sprint 3 — runnable Vibe Discovery increment

The [overall Story, supporting requirements, Sprint 3/4 AC and task responsibility](../requirements/vibe-discovery.md) are the requirements source. Formal acceptance remains with the human team. Legal preview and Android audio mutual exclusion remain assigned to Sprint 4; the final hybrid goal is unchanged.

Published parent: [Story #36](https://github.com/Axfff/Vibe-Player/issues/36). Both sprints' retained AC and task assignments are recorded there.

**2026-11-30 process correction:** the agent roles in the historical task lists
below do not establish confirmed human ownership. The [TA feedback follow-up](../development/review-and-integration.md#november-30-ta-feedback-follow-up)
records the missing #31/#32 pre-merge Review evidence and the reconciliation
procedure. Record actual task-owner acceptances in #36; do not overwrite the old
dates or infer acceptance from implementation. New work follows the
[owner-confirmation rule](../development/workflow.md#confirm-task-ownership).

**Reading this historical record:** the dated results below keep their original
revisions and limitations. For later branch integration and physical-device
evidence, use the [current evidence entry points](../development/review-and-integration.md#read-the-current-state-without-rewriting-history),
then verify the linked PR's latest head and review. In particular, #37 has merged;
the later #69 phone result belongs to its separately identified integration SHA.

Implementation: [draft PR #37](https://github.com/Axfff/Vibe-Player/pull/37). Local cumulative gate at `00bad97b` passes with 37 JVM / 49 Android / 166 Python / 22 web tests, Android 88.47%, backend 96.17%, web 98.42%. The PR's cloud report is measured separately against its actual head.

## 2026-11-11 local-photo continuation

The completed cover branch at `85e53f20` is integrated without replacing existing
Discovery work. Local TinyCLIP now feeds editable photo/atmosphere suggestions
into real catalog discovery. Actual emulator picker → local inference → confirm →
eight real results → browser → save → cold restore is recorded in the
[dated delivery](../development/discovery/local-vision-2026-11-11.md).
The browser still redirects to an Apple regional homepage, so S3-AC5 remains
unpassed. Phone data was preserved during update; phone UI validation awaits
unlock. S3-AC2 has real local-model evidence, while cloud configuration remains
Blocked. Nothing here checks a human AC or replaces the historical results below.

## Inherited state (2026-11-03)

Reused `feat/ai-photo-discovery` at `fa86950d0f8955a8b0718de95f7a0509dedee832`, in the existing independent `Vibe-Player-discovery` worktree. Inspected all repository-listed local worktrees. No additional AGENTS.md was found in this workspace/ancestors. Latest remote main `dc17523be591a72f9fefa98536c61689e4d99ad1` has been merged into this branch, preserving Release 1. `release1` remains `81b22ee5868e0cd5ac6a75472296caab3753a7b5`.

| Module | Inherited actual state |
| --- | --- |
| FastAPI service / model adapter / schema / retry/budgets | Implemented with automated tests; locally runnable |
| iTunes | Previously live search and lookup verified; new bounded live smoke reproduced genuine IDs and storefront HEAD redirect to `/cn/new` |
| Jamendo | Adapter exists; no authorized client/project review, no live completion claim |
| Vision | Adapter exists; mode unconfigured, cloud authorization false, budget zero; S3-AC2 **Blocked** |
| Web developer demo | Existing mock/fixture and live diagnostics, not the Android deliverable |
| Android Discovery / Collection | Absent at inherited SHA; now implemented in `8ef69e0b`, including persistent independent Collection |
| Coverage | Existing backend/web coverage commit `c87d4e6d`; CI agent owns public Gradle/workflow/scope integration. Old measurements exclude new Android code. |

## Current increment and acceptance limits

The native Android manual increment is implemented and installed on a disposable API 33 emulator. The actual sequence was confirmed intent (`city`, `focused`, `piano`, US) → eight live iTunes songs → official browser launch → save → force-stop → reopen Collection. The saved identity survived restart. No audio permission, model call, account sign-in or fixture catalog was used for this demonstration. See the [dated delivery record and AC evidence](../development/discovery/sprint3-delivery-2026-11-03.md), [run instructions](../development/discovery/android-sprint3.md) and [machine-readable build/device record](../development/discovery/evidence/sprint3-device-summary.json).

S3-AC2 remains **Blocked**: no authorized real vision configuration. S3-AC5 is **partial / not accepted**: the validated Apple song link launched Chrome, but this environment redirected it to `/cn/new`, not the target song. Catalog identity validation is not song-page availability. S3-AC8 records that actual limitation rather than treating the complete external-song path as passed. All human acceptance checkboxes remain open.

Feature-only verification at `8ef69e0b`: six new JVM tests, twelve Android Discovery tests, 166 Python tests and 22 web tests passed. The later full fresh cumulative collection, including Release 1 and all new executable production files, passed in the independent CI worktree; its exact candidate/report is recorded separately in the delivery record. No historical measurements replace that fresh gate.

## Delivery sequence and assignments

1. Discovery agent: D3-01 requirements and traceability; D3-02 backend rank/link identity and error cases.
2. Discovery agent: D3-03 Android input/results/photo fallback; D3-04 official links and persistent Collection.
3. Discovery agent: D3-06 behavior tests and disposable emulator real-catalog flow; account owner + Discovery agent: D3-05 only with explicit configuration/authorization.
4. CI agent: E3-01 shared Gradle/workflow, full production inventory, fresh same-SHA Android/Python/web coverage and report publishing. Feature agent supplies tests and exact feature SHA. No concurrent edits to public build files.
5. Humans: review implementation and evidence, assign named members, decide actual AC sign-off. No automated merge or acceptance.

## Sprint 4 retained work

D4-01 second authorized source and legal previews (S4-AC1/2); D4-02 audio focus/local-preview mutual exclusion (S4-AC3); D4-03 full mixed experience and richer feedback (S4-AC4). Photo recognition remains blocked in Sprint 3 rather than being silently moved.

## Source constraints

Read the user's `02-SPRINT3-DISCOVERY-PROMPT.md`, existing backend/provider/API docs and the two-page `Guidelines for DSAA2044 Sprint 3 (2026-27 Fall).pdf`. The course requires a working, testable increment, staged Story/AC/tasks in GitHub, APK generation, automated tests and at least 80% coverage of new/modified executable code including Release 1. It does not prescribe new databases, AI, specific timeout values or classroom slides. Historical research files 06–10 were not present in the provided starter archive; no acceptance numbers are invented from them.
