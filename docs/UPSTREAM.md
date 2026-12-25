# Telegram upstream maintenance

The Phase 0 baseline is [Telegram Android 13.4.6 (7421)](https://github.com/TelegramMessenger/Telegram-Android/commit/4a0740dc2a41e53bbb563eee9dafdcf3999bb8d7), dated 2026-12-08. The original import matched this revision. This versioned source commit is the last reviewed revision. Check release provenance separately when selecting future baselines.

The Git tree is the authoritative inventory of 28 top-level gitlinks. Retrieve exact SHAs and verify initialized nested checkouts with:

```sh
git ls-tree -r HEAD | grep '^160000'
git submodule status --recursive
```

Two nested test262 checkouts specify update=none. The parent pins Media3 at 393837e1b6f2591d0fa943c176fefeb5952955ad and JLatexMath at 7f5bf74af829081093b01155dbdd85acd2ee7c90. Keep .gitmodules URLs and gitlinks intact. No YGram native patches are required yet.

## Standalone history

The public history starts with the YGram source release. Keep upstream as a read-only reference. Compare each reviewed upstream revision against the pinned baseline and port changes on a branch from origin/master. Keep unrelated histories, local testing branches and private release tooling outside the public graph.

## Review procedure

1. Keep origin at https://github.com/abhatia1435/YGram and upstream at https://github.com/TelegramMessenger/Telegram-Android. Add the upstream remote once per clone. Fetch upstream and review version commits since the recorded SHA, including native pointers and license changes.
2. On a short maintenance branch from master, integrate a selected reviewed revision, resolve conflicts using [FEATURE_MAP.md](FEATURE_MAP.md), then update pinned submodules recursively. Avoid submodule --remote. If a native change becomes unavoidable, record the base SHA, rationale, license and repeatable patch with an apply check.
3. Recheck wrapper digest, SDK pins, version scheme, beta identity, signing, Firebase, authorized endpoints and generated resources. Run the build, tests and device regression before requesting review. Update the baseline only after review.

## Future automation

A weekly upstream-check can compare the recorded SHA to official version commits and report candidates without merging. A manual debug-build for trusted revisions may use protected credentials after owner review. Nightlies should skip unchanged revisions. Stable release automation requires explicit owner authorization, signing policy, source availability, checksum verification and an approved channel. None of these jobs are scheduled in Phase 0.
