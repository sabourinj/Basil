# Basil hub

Start Basil sessions here. This repo holds no app code: it maps the suite, and `.claude/settings.json` adds the
six sibling repos as working directories, so one session can read, change, test and ship all of them.
Machine-specific facts (Home Assistant host, Pi hostname, device names, adb serials) go in `CLAUDE.local.md`,
which is gitignored. Never put them in this file: the repo is public.

The user works on both a Mac and a Windows PC, so commands here must read the same on both. Python always runs
through [uv](https://docs.astral.sh/uv/) (`uv run ...`), never `python3`, `.venv/bin/...` or `.venv\Scripts\...`.
Shell scripts like `scripts/status.sh` run in Git Bash on Windows.

## The repos (all siblings of this folder)

| Repo | Stack | Tests | Branching and commits |
|---|---|---|---|
| `../basil-server` | Python 3.11+ (uv uses 3.12, like the Docker image), FastAPI, SQLite on grocy's schema | `cd server && uv run pytest -n auto` (in parallel; GitHub Actions runs it too) | Straight to `main`, once CI passes on a branch. Every commit is a release: "Summary sentence (0.1.9)" |
| `../basil-web` | Plain HTML/CSS/JS in `basil/www/`, no build step, nginx | None. Demo: `cd basil/www && uv run --no-project python -m http.server 8766`, open `demo.html` | Straight to `main`. Every commit is a release: "0.5.6: summary" |
| `../basil-android` | Kotlin, Compose, Ktor, kotlinx.serialization | `./gradlew testDebugUnitTest` | Feature branch, PR into `main`. Version bumped only at a release |
| `../basil-capture` | Python on a Pi (`pi/`), ESPHome displays (`hmi/`), MQTT | `cd pi && uv run --no-project --with "paho-mqtt>=1.6,<2.0" --with PyYAML --with requests --with pyserial python -m unittest discover -s tests` (not `--with-requirements`: `evdev` only builds on Linux) | Feature branch, PR into `main`. No versions |
| `../basil-bulk` | ESPHome C++ (`hmi/`), Python tools (`tools/`) | `cd tools && uv run --no-project python -m unittest discover -s tests` | Mostly straight to `main`. No versions |
| `../basil-ha` | Home Assistant custom integration (Python 3.13+) with its dashboard cards (plain JS, no build step) | `uv run --python 3.13 --group test pytest`. Cards: `demo/index.html` | Straight to `main`. A release is a GitHub release `v<version>`, which HACS offers |

* **basil-android**: its base branch is `main`, renamed from `master` in December 2026. A checkout made before then
  still has `master`: run `git status` and confirm the base branch before starting work there. The README's
  "Retrofit/Moshi" is out of date: the app uses Ktor.
* **basil-server**: its tests run on GitHub Actions (`.github/workflows/tests.yml`) on every push, and gate
  releases: a commit goes to a branch first and `main` is fast-forwarded to it once its run passes, since Home
  Assistant builds whatever reaches `main` (the `/deploy` skill has the steps). Locally, run the test files for
  what you changed; the full suite is optional.
* **basil-bulk**: the bulk rules exist twice, in `hmi/basil_bulk.h` and `tools/basil_bulk_rules.py`. Change both
  together.
* **basil-ha**: the cards only read the integration's entities and call Home Assistant's `todo.*` services, so
  the API key never reaches a browser. Its own CLAUDE.md has the rest.
* **Hands off**: `basil-server/data/` (a real database and API key), any `secrets.yaml`, and the Pi's
  `pi/config.yaml`.

## Direction: separating from grocy

Basil started as grocy clients and is becoming its own system (decided December 2026). Factor this into every
design:

* **basil-server may drift from grocy.** New tables and columns, and new or changed endpoints, are allowed.
  Grocy's schema and API are where it started, not a limit. Prefer a clean Basil design to squeezing a feature into
  grocy's shapes (userfields, `user_settings`, `permission_hierarchy` rows and the like).
* **"Import from Grocy" is permanent.** It is grocy users' upgrade path (`server/basil_server/services/grocy_import.py`).
  Every schema change must say how imported grocy data fills it, and come with importer tests.
* **Clients still work against an unmodified grocy server, for now.** That is a transition, not a goal: a feature
  may be basil-server-only, as long as clients hide it on grocy. Ask before dropping grocy support from a client.

## The contract

Clients speak grocy's REST API under `/api`, with the key in a `GROCY-API-KEY` header, plus basil-server's own
API. basil-server is the reference implementation. Grocy's own spec is
`basil-server/server/basil_server/grocy.openapi.json`.

* **Basil-only API** goes under its own prefix: `/api/admin/...` exists already for the server's admin page. A
  feature that clients use goes under `/api/basil/...`. Advertise it in the `server` object that basil-server adds
  to `/api/system/info` (grocy has no such object), and have clients hide the feature when it isn't listed.
* **Changing a grocy endpoint** in basil-server: clients must still handle grocy's version while they support
  grocy servers.
* **Schema changes**: before adding a table or column to basil-server, raise the data-model plan with the user,
  including how the importer fills it. Basil's migrations are numbered from 9001, apart from grocy's.
* **Contract tests**: `contract/` checks every call each client makes against basil-server's routes. The web and
  Android calls are read from their source, so new calls are covered automatically. Capture's, Bulk's and
  Home Assistant's calls are listed by hand in `CALLS`: add to them when those clients change. Run them with
  `uv run --project ../basil-server/server pytest contract` from this folder.
* **The API description**: basil-server describes its whole API as OpenAPI 3.1 (`server/basil_server/apidoc.py`,
  served at `/api/openapi/specification`), and the hub publishes it on GitHub Pages from `docs/api/openapi.json`.
  A new or changed `/api/basil` or `/api/admin` route gets its models there, with `doc()`: basil-server's tests
  fail on any answer the description doesn't match. After any basil-server API change or release, regenerate
  the hub's copy with `uv run --project ../basil-server/server python scripts/api_spec.py`; `contract/` fails
  while it's out of date.

## Building a feature across repos

1. Say which repos the feature touches and why, before writing code.
2. Server first: routes and tests in basil-server, plus importer changes and tests if the schema changes.
3. Add the new calls to `contract/` and run it.
4. Then the clients. Where a repo uses branches, give the branch the same name in every repo.
5. Run the tests of every repo you touched, plus `contract/`.
6. Ship with the `/deploy` skill, which knows each repo's release steps and the order.

`scripts/status.sh` prints every repo's branch, uncommitted changes, unpushed commits and version. Run it at the
start and the end of cross-repo work.

## Backlog

The backlog for the whole suite is this hub's GitHub Issues (`sabourinj/Basil`), even for work in one repo. When
the user says to note something for later, or work turns up that isn't being done now, open an issue with
`gh issue create --repo sabourinj/Basil`: what and why, which files, and enough to start on it cold. Label it
with each repo it touches (`server`, `web`, `android`, `capture`, `bulk`, `ha`) and `bug` or `enhancement`. Before
starting work, `gh issue list --repo sabourinj/Basil` shows what's waiting.

Close an issue from the commit or PR that ships it: "Fixes sabourinj/Basil#12" in the message. Issues are
public, like this file: no machine-specific details.

Everything happens in the hub: the six app repos have Issues and Discussions turned off, and questions, ideas
and release announcements go in the hub's Discussions.

## Pushing

Command-line git may have no GitHub credentials on a machine where GitHub Desktop holds them (`CLAUDE.local.md`
says which). If a push fails with "could not read Username", the user needs to run `gh auth login` and then
`gh auth setup-git`, or push from GitHub Desktop.
