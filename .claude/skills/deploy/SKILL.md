---
name: deploy
description: Ship Basil changes to every repo they touch, in dependency order (basil-server, basil-web, basil-android, basil-capture, basil-bulk, basil-ha). Use when the user says deploy, ship, release or push for Basil work, or at the end of a cross-repo feature.
---

# Deploy Basil

Asking for this skill is the go-ahead to push the work at hand's branches, open their PRs, merge them once their
checks pass, and release. Still ask first before tagging an Android release, before pushing or merging anything
unrelated to that work, and before anything that runs on the user's devices (an OTA flash, restarting the Pi
service).

Every repo works through pull requests (CLAUDE.md, "Branches and pull requests"): nothing is committed to `main`
directly, releases included. Merge with `gh pr merge <n> --repo sabourinj/<repo> --merge --delete-branch`.

## 1. See what needs shipping

Run `scripts/status.sh` from the hub, and list the open PRs of the repos the work touched
(`gh pr list --repo sabourinj/<repo>`). A repo needs shipping if this work has an open PR there, or a branch (or
uncommitted changes) not yet in one: push it and open its PR first. Leave everything else alone, and mention any
unrelated changes or PRs you saw.

## 2. Check before shipping

For every repo you're about to ship, run its tests (see CLAUDE.md), then the contract tests from the hub:
`uv run --project ../basil-server/server pytest contract`. Stop and report if anything fails.

basil-server is the exception: its full suite runs on GitHub Actions and gates the release (step 3), so locally
run the test files for what you changed (`uv run pytest tests/test_x.py`, or `uv run pytest -n auto` for
everything). The contract tests still run here.

## 3. Ship in this order

Server first, so a client never calls an endpoint that isn't live yet. Skip repos with nothing to ship.

### basil-server (Home Assistant add-on, built on the user's Home Assistant)
Home Assistant builds whatever reaches `main`, so a merged feature PR without a version bump ships code under the
old version number. Merge feature PRs and their release PR together, one after the other.
1. Merge the work's feature PRs once each one's Tests run passes (`gh pr checks <n> --repo sabourinj/basil-server
   --watch`; about two minutes). If two conflict, resolve it on the later branch (merge `origin/main` into it,
   push, wait for its checks), never on `main`.
2. Release PR: a branch `release-X.Y.Z` from the new `origin/main`. Pick the version (patch for fixes and small
   features, minor for something large) and set it in all four places: `server/config.yaml` `version:`,
   `server/pyproject.toml` `version`, `server/basil_server/config.py` `VERSION`, and `server/CHANGELOG.md`, where
   `## Unreleased` becomes `## X.Y.Z` (user-facing bullets, same tone as the sections below it; add any merged
   change that has no line yet). Run `uv lock` in `server/`, so `uv.lock` records the new version too. Then
   check `head -5 server/CHANGELOG.md` shows `## X.Y.Z`, not `## Unreleased`: the file has CRLF line endings,
   and a replacement written for `\n` misses silently.
3. Commit as "Summary sentence (X.Y.Z)", push, open the PR with that title, wait for its checks, and merge it.
   A PR that changes only tests, CI or docs needs no version and no release PR.
4. Regenerate the published API description in the hub (`uv run --project ../basil-server/server python
   scripts/api_spec.py`), which carries the version, and ship the hub's `docs/api/openapi.json` in a hub PR
   ("API description for basil-server X.Y.Z"), merged once it's open: GitHub Pages serves it from `main`.
5. The user updates it in Home Assistant: Settings › Add-ons › Basil Server › Update (or ⋮ › Check for updates
   first). Home Assistant builds the image itself, so the merge is the whole release. Updating through Home
   Assistant's API instead (`update.install` on the add-on's update entity): pass `"backup": false`. The user
   doesn't want add-on backups before these updates; skipping them saves time.

### basil-web (Home Assistant add-on)
basil-web has no CI, so check the merged result before releasing it: serve `basil/www` from the release branch
(`uv run --no-project python -m http.server <port>`, on a port no other session is using) and open every page of
`demo.html`, with no console errors.
1. Merge the work's feature PRs. Resolve conflicts on the later branch, as for the server.
2. Release PR: a branch `release-X.Y.Z` from the new `origin/main`, bumping the version in three places:
   `basil/config.yaml` `version:`, `basil/www/app.js` `const VERSION`, and `basil/CHANGELOG.md`, where
   `## Unreleased` becomes `## X.Y.Z` (check it, as for the server).
3. Commit as "X.Y.Z: summary", push, open the PR with that title and merge it.
4. The user updates the Basil add-on in Home Assistant, as for the server.

### basil-ios
1. Feature branch, PR into `main`, merged when the user says so, like basil-android. Tests (`cd BasilKit && swift
   test`) and builds run only on a Mac.
2. A release is the user's call: bump `MARKETING_VERSION` in `Basil.xcodeproj/project.pbxproj`, merge, and tag
   `vX.Y.Z`. The user builds and signs it in Xcode.

### basil-android
1. Each feature has its own PR into `main`. Merge only when the user says so.
2. For the user to try it: `./gradlew assembleDebug`. If `adb devices` lists a device, install the debug APK from
   `app/build/outputs/apk/debug/` with `adb install -r`. The debug build installs as `com.basil.grocyscanner.dev`,
   next to the release app.
3. A release is the user's call: bump `app-version-name` in `gradle/libs.versions.toml` (`versionCode` is set
   from the build time on its own), merge, and tag `vX.Y.Z`. The user builds the signed APK in Android Studio;
   the keystore is not in the repo.

### basil-capture
1. Feature branch, PR into `main`, merged when the user says so.
2. Pi service (`pi/`): once merged, update from the Pi's web admin (port 8088, "update"), or over ssh:
   `cd ~/basil-capture && git pull && sudo systemctl restart basil-capture basil-capture-web`.
3. Display firmware (`hmi/`, the SenseCAP Indicator): `esphome run hmi/basil-hmi.yaml`,
   OTA after the first USB flash. Or the user clicks Install in the ESPHome dashboard.

### basil-bulk
1. Feature branch, PR into `main`, merged as above. If you changed the bulk rules, check that `hmi/basil_bulk.h`
   and `tools/basil_bulk_rules.py` still agree.
2. ESPHome Builder pulls `hmi/basil-bulk.yaml` from GitHub when it builds, so the user clicks Install on the panel
   in the ESPHome dashboard. From the command line:
   `cd hmi && esphome -s device reterminal run basil-bulk.yaml`.

### basil-ha
1. Merge the work's feature PRs. Then a release PR that bumps `version` in
   `custom_components/basil/manifest.json`, `pyproject.toml` and `BASIL_CARDS_VERSION` in
   `custom_components/basil/www/basil-cards.js` together. Run its tests, and merge it.
2. Make a GitHub release: `gh release create v<version> --repo sabourinj/basil-ha --generate-notes`. HACS offers
   the new release as an update; the user installs it in HACS and restarts Home Assistant. Browsers fetch the
   new cards by themselves (the card URL carries the version).

## 4. Report

Finish with a short table: repo, new version (or branch/PR), pushed or not, and what the user still has to do
(update an add-on, install firmware, merge a PR, sign an APK). Machine-specific details (hosts, device names) are
in `CLAUDE.local.md` if it exists.
