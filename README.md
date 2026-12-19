<h1>
  <picture>
    <source media="(prefers-color-scheme: dark)" srcset="docs/header-dark.svg">
    <img src="docs/header.svg" alt="Basil" height="64">
  </picture>
</h1>

### *Scan things in and out, see what's in the cupboard, plan meals and shop.*

Basil is a family of small apps for keeping a home pantry honest. This repository is the hub: it maps how the
apps fit together and holds the tooling for building a feature across all of them.

> **Looking for the Android app?** It moved to **[sabourinj/basil-android](https://github.com/sabourinj/basil-android)**
> in December 2026. This repository was the Android app until then; its code, issues and releases (v3.2.0 and
> earlier) all live there now.

## The apps

| Repository | What it is | Runs on |
|---|---|---|
| [basil-android](https://github.com/sabourinj/basil-android) | The scanning-first app: stock, meal plan, shopping | Android phones and barcode-scanner PDAs |
| [basil-web](https://github.com/sabourinj/basil-web) | The same everyday screens in a browser | Home Assistant add-on, or any static web server |
| [basil-server](https://github.com/sabourinj/basil-server) | The back end. Speaks grocy's REST API on grocy's database | Home Assistant add-on, or Docker |
| [basil-capture](https://github.com/sabourinj/basil-capture) | Scan an item as you use it up; a screen shows what happened | Raspberry Pi + USB scanner + ESP32 display |
| [basil-bulk](https://github.com/sabourinj/basil-bulk) | A touch panel for things bought by the case | reTerminal D1001 with ESPHome |

Every app talks [grocy](https://grocy.info/)'s REST API with a `GROCY-API-KEY` header, so each one works against
**basil-server** or against an unmodified **grocy** server.

```
 basil-android ─┐
 basil-web ─────┤
 basil-capture ─┼──  grocy REST API  ──►  basil-server  (or grocy)
 basil-bulk ────┘
```

## Working on the whole suite

Clone the hub and the apps side by side:

```bash
for r in Basil basil-android basil-web basil-server basil-capture basil-bulk; do
  git clone https://github.com/sabourinj/$r.git
done
```

* `scripts/status.sh` shows every repo's branch, uncommitted changes, unpushed commits and version.
* `contract/` holds contract tests: the API calls each app makes, run against basil-server. They run in
  basil-server's environment through [uv](https://docs.astral.sh/uv/), with the same command on macOS, Windows
  and Linux:

  ```bash
  uv run --project ../basil-server/server pytest contract
  ```

* `CLAUDE.md` and `.claude/` set up [Claude Code](https://claude.com/claude-code) to work across all the repos
  from here, including a `/deploy` skill that ships a change to every app it touches, in the right order.

## License

MIT. See [LICENSE](LICENSE).
