<h1>
  <picture>
    <source media="(prefers-color-scheme: dark)" srcset="docs/header-dark.svg">
    <img src="docs/header.svg" alt="Basil" height="64">
  </picture>
</h1>

### *Scan things in and out, see what's in the cupboard, plan meals and shop.*

Basil keeps track of what's in your home: the food in the pantry and freezer, and your own lists of anything
else, like books, tools or warranties. You scan a barcode when something comes in or gets used up, and Basil
keeps the count. It plans the week's dinners from what you have, and builds the shopping list from what's
running low.

It's self-hosted: your data stays on your own server at home, not in someone else's cloud.

| Scan | Stock | Plan |
|:---:|:---:|:---:|
| <img alt="Scanning a loaf of bread" src="https://raw.githubusercontent.com/sabourinj/basil-android/main/docs/screenshots/scan.png" width="220"> | <img alt="What's in stock, by location" src="https://raw.githubusercontent.com/sabourinj/basil-android/main/docs/screenshots/stock.png" width="220"> | <img alt="The week's meal plan" src="https://raw.githubusercontent.com/sabourinj/basil-android/main/docs/screenshots/plan.png" width="220"> |

## Why several apps?

Groceries get counted in different places: at the counter with bags in both hands, at the freezer in the garage,
at a desk planning the week. So Basil comes in pieces, each built for one place. They all share **one server**,
so a scan on any of them shows up on all the others straight away.

| Piece | What it does | Where it goes | Do you need it? |
|---|---|---|---|
| **[Basil Server](https://github.com/sabourinj/basil-server)** | Keeps everything: your stock, lists, meal plan and users | A Home Assistant add-on, or Docker | Yes, or an existing Grocy server (see below) |
| **[Basil for Android](https://github.com/sabourinj/basil-android)** | Scan, check stock, plan and shop | Any Android phone, or a handheld barcode scanner | The main app for most people |
| **[Basil Web](https://github.com/sabourinj/basil-web)** | The same screens in a browser, plus setting things up | Any computer or tablet, or inside Home Assistant | Handy for planning and set-up |
| **[Basil Capture](https://github.com/sabourinj/basil-capture)** | A scanner that stays put: scan an item as you use it up, and a small screen shows what happened | A Raspberry Pi with a USB scanner, by the pantry or bin | Optional |
| **[Basil Bulk](https://github.com/sabourinj/basil-bulk)** | A touch panel for things bought by the case: tap to take one | A wall-mounted touch screen | Optional |

```
  Phone or scanner ─┐
  Web browser ──────┤
  Capture scanner ──┼──►  Basil Server  (or Grocy)
  Bulk panel ───────┘
```

## Already using Grocy?

Basil started as a friendlier way to use [Grocy](https://grocy.info/), and it still speaks Grocy's language. You can
take either path:

* **Keep Grocy.** Point the Basil apps at your Grocy server and they work with it as it is. Nothing to move.
* **Switch to Basil Server.** On Basil Server's admin page, **Import from Grocy** copies your products, stock,
  recipes, meal plan, chores, lists and users across. It replaces whatever is on Basil Server, so do it first.
  Grocy itself is only read, never changed, so you can try Basil and keep Grocy until you're sure.

Basil Server is where new features land: per-person access (someone who can only see the library list, say),
labels for your own lists, a menu that follows you to every device, and a shared AI key. On a plain Grocy
server the apps simply leave those out.

## Getting started

1. **Install Basil Server.** In Home Assistant, add this repository under Settings › Add-ons › Add-on store ›
   Repositories: `https://github.com/sabourinj/basil-server`, then install **Basil Server**. Or run it with
   Docker (see its README).
2. **Sign in** on its admin page and change the default password. Moving from Grocy? Run Import from Grocy now.
3. **Add the apps you want.** On Basil Web's More page, **Connect a phone** shows a QR code: scan it with Basil for
   Android and it's signed in as you. Capture and Bulk pair the same way, from the admin page.

## Help and ideas

Questions, ideas and bug reports all go here, in this repository:
[Issues](https://github.com/sabourinj/Basil/issues) for bugs and requests,
[Discussions](https://github.com/sabourinj/Basil/discussions) for questions and ideas.

## For developers

This repository is the hub. It holds no app code: it maps how the apps fit together, and holds the tools for
changing all of them at once.

* **The API** is described in OpenAPI 3.1 in [docs/api](docs/api/): Grocy's REST API plus Basil Server's own.
  A running server also serves its copy at `/api/openapi/specification`.
* **Contract tests** in `contract/` check every call each app makes against Basil Server:
  `uv run --project ../basil-server/server pytest contract`, with the six repos cloned side by side.
* `scripts/status.sh` shows every repo's branch, changes and version. `CLAUDE.md` and `.claude/` set up
  [Claude Code](https://claude.com/claude-code) to work across all the repos from here.

## License

MIT. See [LICENSE](LICENSE).
