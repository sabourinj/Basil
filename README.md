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
| **[Basil for Home Assistant](https://github.com/sabourinj/basil-ha)** | Cards for the shopping list, stock to use up, today's meals and chores due | A Home Assistant dashboard, like a wall tablet | Optional. [Setup guide](docs/home-assistant.md) |

| On a handheld scanner | Capture, by the pantry | Bulk, in the garage |
|:---:|:---:|:---:|
| <img alt="Basil for Android on a handheld barcode scanner in its cradle, showing a scanned product" src="docs/images/android-pda.jpg" width="220"> | <img alt="Basil Capture's small screen, Ready to Scan, beside a countertop barcode scanner" src="docs/images/capture.jpg" width="290"> | <img alt="Basil Bulk's wall panel on a pegboard, showing 69 AAA batteries with Take 1 to Take 4 buttons" src="docs/images/bulk.jpg" width="220"> |

```
  Phone or scanner ─┐
  Web browser ──────┤
  Capture scanner ──┼──►  Basil Server  (or Grocy)
  Bulk panel ───────┤
  Home Assistant ───┘
```

## Your own lists

Beyond food, you can make a list of anything, with the fields you choose: text, dates, pictures, choices, yes or no.
Some ideas:

* **Plants**: what each one is, where it lives, when it was last watered or repotted, and a photo.
* **Warranties**: what you bought, where, the receipt and the date the cover ends. Filter for what runs out soon.
* **Maintenance**: the furnace filter, the smoke alarms, the car. When it was done and when it's due next.
* **Tools**: what you own and where it's kept, with a printed label on each one to scan.
* **Books and music**: scan the barcode and Basil fills in the title, author or artist and cover.

## Already using Grocy?

Basil's apps grew up as a friendlier way to use [Grocy](https://grocy.info/), and they still speak Grocy's language.
You can take either path:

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

## Since 2010

Basil began in 2010 as a touchscreen netbook in a bamboo stand on the kitchen counter, with a barcode scanner
beside it: Add, Remove, Search and Shopping, and a warning when something was about to expire. The jobs haven't
changed much. The devices have.

<img alt="Basil in 2010: a Lenovo touchscreen netbook in a bamboo stand showing Add, Remove, Search and Shopping buttons, with a Symbol barcode scanner beside it" src="docs/images/2010-first-install.jpg" width="440">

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
  `uv run --project ../basil-server/server pytest contract`, with the seven repos cloned side by side.
* `scripts/status.sh` shows every repo's branch, changes and version. `CLAUDE.md` and `.claude/` set up
  [Claude Code](https://claude.com/claude-code) to work across all the repos from here.

## License

MIT. See [LICENSE](LICENSE).
