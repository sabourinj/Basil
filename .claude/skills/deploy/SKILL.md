---
name: deploy
description: Ship Basil changes to every repo they touch, in dependency order (basil-server, basil-web, basil-android, basil-capture, basil-bulk, basil-ha). Use when the user says deploy, ship, release or push for Basil work, or at the end of a cross-repo feature.
---

# Deploy Basil

Asking for this skill is the go-ahead to commit and push the changes of the work at hand. Still ask first before
tagging an Android release, before pushing anything unrelated to that work, and before anything that runs on the
user's devices (an OTA flash, restarting the Pi service).

## 1. See what needs shipping

Run `scripts/status.sh` from the hub. A repo needs shipping if it has uncommitted changes or unpushed commits that
belong to this work. Leave everything else alone, and mention any unrelated changes you saw.

## 2. Check before shipping

For every repo you're about to ship, run its tests (see CLAUDE.md), then the contract tests from the hub:
`uv run --project ../basil-server/server pytest contract`. Stop and report if anything fails.

basil-server is the exception: its full suite runs on GitHub Actions and gates the release (step 3), so locally
run the test files for what you changed (`uv run pytest tests/test_x.py`, or `uv run pytest -n auto` for
everything). The contract tests still run here.

## 3. Ship in this order

Server first, so a client never calls an endpoint that isn't live yet. Skip repos with nothing to ship.

### basil-server (Home Assistant add-on, built on the user's Home Assistant)
1. Pick the next version (patch for fixes and small features, minor for something large). Set it in all four
   places: `server/config.yaml` `version:`, `server/pyproject.toml` `version`, `server/basil_server/config.py`
   `VERSION`, and a new `## X.Y.Z` section at the top of `server/CHANGELOG.md` (user-facing bullets, same tone as
   the sections below it). Then run `uv lock` in `server/`, so `uv.lock` records the new version too.
2. Commit as "Summary sentence (X.Y.Z)" on `main`, rebased onto `origin/main`. Home Assistant builds whatever
   reaches `main`, so `main` moves only once CI passes: push the commit to a branch first,
   `git push origin HEAD:refs/heads/release-X.Y.Z`, and wait for its Tests run
   (`gh run list --repo sabourinj/basil-server --branch release-X.Y.Z`, then `gh run watch <id> --exit-status`;
   it takes about two minutes). If it fails, fix it, amend, force-push the branch and wait again; `main` is
   untouched. Once it's green, fast-forward `main` to it: `git push origin release-X.Y.Z:main` (refused if `main`
   moved meanwhile: rebase, push the branch again and rerun), then delete the branch
   (`git push origin --delete release-X.Y.Z`). A commit that changes only tests or CI needs no version and no
   release: it goes through the same branch and gate, with a plain sentence as its message.
3. Regenerate the published API description in the hub (`uv run --project ../basil-server/server python
   scripts/api_spec.py`), which carries the version, then commit and push the hub's `docs/api/openapi.json`:
   GitHub Pages serves it from there.
4. The user updates it in Home Assistant: Settings › Add-ons › Basil Server › Update (or ⋮ › Check for updates
   first). Home Assistant builds the image itself, so the push is the whole release. Updating through Home
   Assistant's API instead (`update.install` on the add-on's update entity): pass `"backup": false`. The user
   doesn't want add-on backups before these updates; skipping them saves time.

### basil-web (Home Assistant add-on)
1. Bump the version in three places: `basil/config.yaml` `version:`, `basil/www/app.js` `const VERSION`, and a new
   `## X.Y.Z` section at the top of `basil/CHANGELOG.md`.
2. Commit as "X.Y.Z: summary" and push `main`.
3. The user updates the Basil add-on in Home Assistant, as for the server.

### basil-android
1. Work on a feature branch. Push it and open a PR into `main`. Merge only when the user says so.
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
1. Commit and push `main`. If you changed the bulk rules, check that `hmi/basil_bulk.h` and
   `tools/basil_bulk_rules.py` still agree.
2. ESPHome Builder pulls `hmi/basil-bulk.yaml` from GitHub when it builds, so the user clicks Install on the panel
   in the ESPHome dashboard. From the command line:
   `cd hmi && esphome -s device reterminal run basil-bulk.yaml`.

### basil-ha
1. Bump `version` in `custom_components/basil/manifest.json`, `pyproject.toml` and `BASIL_CARDS_VERSION` in
   `custom_components/basil/www/basil-cards.js` together. Run its tests. Commit and push `main`.
2. Make a GitHub release: `gh release create v<version> --repo sabourinj/basil-ha --generate-notes`. HACS offers
   the new release as an update; the user installs it in HACS and restarts Home Assistant. Browsers fetch the
   new cards by themselves (the card URL carries the version).

## 4. Report

Finish with a short table: repo, new version (or branch/PR), pushed or not, and what the user still has to do
(update an add-on, install firmware, merge a PR, sign an APK). Machine-specific details (hosts, device names) are
in `CLAUDE.local.md` if it exists.
