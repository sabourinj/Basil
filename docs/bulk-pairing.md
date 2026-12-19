# Plan: pair Bulk panels with Basil Server

Status: **shipped** (19 December 2026).

* **Server**: basil-server 0.3.1. Migration 9007, `devices.py`, the pair route, the admin page's Devices card
  (Bulk rows and settings, "Add a device"), and tests (`tests/test_bulk_devices.py`, plus a Bulk in the grocy
  import test).
* **Contract**: Bulk's `CALLS` and a pairing test in `contract/test_bulk.py`.
* **Bulk**: basil-bulk PR #1, merged. The firmware hasn't been compiled yet: ESPHome couldn't be installed on
  the PC it was written on. The first build in the Builder should check the list under "Tests" below.
* **Changed from the plan**: the heartbeat sends `sync_age_sec` (seconds since the last full sync) instead of
  `last_sync`, because the panel has no clock. The pairing helpers are in a new `hmi/basil_pairing.h`, not in
  `basil_bulk.h`. The first server that pairs a Bulk is 0.3.1, not 0.3.0.

## Goal

Today a Bulk panel (the reTerminal D1001) is set up by hand. `hmi/secrets.yaml` holds `grocy_url` and
`grocy_api_key`, and both are compiled into the firmware. `basil-bulk.yaml` reads them in every request: four
`http_request` actions (product pages, one product's stock, consume, inventory) plus the shopping-list add. The
userfield name (`bulk`) and the shopping list (`1`) are compile-time substitutions too.

After this work:

* **A Bulk pairs itself on the panel.** An unpaired panel shows a "Pair with Basil Server" screen. You type the
  server's address and the 8-character code from the server's admin page on the panel's touchscreen. No secrets
  file needs a URL or a key, and changing servers needs no rebuild.
* **Each Bulk is a device on the server** in the same Devices card as the Captures. It has its own revocable key,
  its own settings (the bulk userfield and the shopping list) and its own status.
* **Bulk still works against a grocy server.** Set the `grocy_url` and `grocy_api_key` substitutions and the
  panel skips pairing and runs exactly as it does today.

Repos: **basil-server** (the `bulk` device kind, per-kind settings, the admin page), **the hub** (`contract/`
and this plan) and **basil-bulk** (the pairing screen, the stored key, config and heartbeat). basil-capture,
basil-web and basil-android don't change.

## Why typing, and not a QR code

Capture pairs by scanning the server's `basilpair:` QR code with its own barcode scanner. The reTerminal has no
camera and no scanner, so it can't read a QR code. It also can't receive one from a phone without running a web
server, which would need its own sign-in. Typing is a one-time job, and the touchscreen already has an LVGL
keyboard to hand.

* **The code** is 8 Crockford base32 characters. The server already ignores case, spaces and dashes, and reads
  O, I and L as 0, 1 and 1.
* **The address** (for example `http://192.168.1.10:9283`) is the long part. The field starts filled in from an
  optional `basil_server_hint` substitution, so a household that sets it once in the Builder's stub types only
  the code. It is empty by default.
* **Later, not now:** finding the server by itself. That would need the server to announce itself over mDNS and
  the panel to browse for it. ESPHome has no mDNS browse action today.

## 1. Server (basil-server)

### Schema: migration 9007

9005 is chores (the Act as work) and 9006 is claimed by `module-permissions.md`, so this takes 9007.

SQLite can't change a `CHECK` in place, so the migration rebuilds `basil_devices` with two changes:

```sql
kind TEXT NOT NULL CHECK(kind IN ('capture', 'bulk')),
topic_prefix TEXT UNIQUE,          -- was NOT NULL: a Bulk has no MQTT topics
```

Every existing row is copied over unchanged. `UNIQUE` still holds for Captures, and SQLite allows any number of
NULLs.

**Import from Grocy:** grocy has no devices, so nothing comes from grocy. The import already carries Basil
Server's own devices across with their keys (`grocy_import.py`, the `basil_devices` block), and it copies the
rows as they are, so a Bulk row and its NULL prefix come across like any other. A new importer test pairs one
Capture and one Bulk, imports, and checks that both are still paired with the right kind, settings and prefix.

### Pairing

* **The device says what it is.** `POST /api/basil/devices/pair` takes an optional `kind`. Leaving it out means
  `capture`, so Capture PR #31's Pi, which doesn't send one, still pairs as before. An unknown kind gets a 400.
* **Codes stop carrying a kind.** One "Add a device" code pairs either a Capture or a Bulk, so the admin doesn't
  have to choose. `pairing-code` still accepts `kind` and ignores it.
* **A Bulk gets no topic prefix and no MQTT broker.** For a Bulk, `config_for` returns `"mqtt": null`, so the
  broker password never reaches a panel that has no use for it.

### Per-kind settings

`DEFAULT_SETTINGS` splits by kind. Capture's settings are unchanged. Bulk's are:

| Setting | Default | Replaces |
|---|---|---|
| `bulk_field` | `"bulk"` | the `grocy_bulk_field` substitution |
| `shopping_list_id` | `1` | the `grocy_list_id` substitution |

`clean_settings` checks against the device's kind. `bulk_field` must be a userfield name (letters, digits and
`_`, up to 40 characters).

### Heartbeat

The heartbeat also accepts `item_count` and `sync_age_sec`. They go into `status` with the rest, which is already
JSON, so there's no new column.

### Admin page

* The Devices card's button becomes **Add a device**. The code dialog shows the QR code for a Capture, plus the
  code in large type and the server address as plain text, for typing on a Bulk.
* A Bulk's row shows its name, online or offline, its firmware build, its item count and its last sync. It shows
  no topic prefix and no ESPHome substitutions.
* Editing a Bulk sets its name, the user it acts as, the bulk userfield and the shopping list.

`device_pairing` stays the feature flag. A server older than this release records a Bulk as a Capture, because
it ignores `kind`. The panel checks `device.kind` in the answer and refuses to pair with "This Basil Server is
too old to pair a Bulk panel. Update it, then remove the Capture this made on its Devices card."

## 2. Contract (hub)

* Add `POST /basil/devices/pair`, `GET /basil/devices/me/config` and `POST /basil/devices/me/heartbeat` to
  Bulk's `CALLS` in `contract/test_bulk.py`.
* A test that pairs with `kind: "bulk"` and checks that the answer has a key, `mqtt: null` and the bulk
  settings, and that the key then reads `/objects/products`.

## 3. Bulk (basil-bulk)

### Where the key lives

Two ESPHome `text` entities (`platform: template`, `restore_value: true`, `internal: true`): the server address
(up to 120 characters) and the API key (64). They're kept in the panel's flash, written only when it pairs or
unpairs. `internal` keeps them out of the ESPHome API, so Home Assistant never sees the key. The two settings
(`bulk_field` and `shopping_list_id`) are restored globals, so a panel whose server is down still starts with
what it last had.

Every request builds its URL and its `GROCY-API-KEY` header from these values (templatable lambdas) instead of
from `${grocy_url}` and `!secret grocy_api_key`. `basil_bulk.h` already takes the bulk field as a runtime
argument, so the rules in `basil_bulk.h` and `tools/basil_bulk_rules.py` don't change.

### Grocy and upgrading

* `grocy_url` and `grocy_api_key` become substitutions that default to empty. When both are set, the panel uses
  them and never shows the pairing screen. That's the grocy path, set in the Builder's stub file.
* `secrets.yaml` loses `grocy_url` and `grocy_api_key`. `tools/` still reads them from there, from the
  environment or from the command line, so a key made on the admin page works for the tools.
* **Your panel today:** after this update it boots unpaired, because `basil-bulk.yaml` no longer reads those
  secrets. Pair it once from the Devices card.

### Screens

* **Boot:** with no stored key and no grocy override, the panel goes from "Connecting..." to the pairing screen
  instead of the list.
* **Pairing screen** (`pair_page`), in the banner style of the other pages:
  * "Pair with Basil Server". On the server's admin page, open Devices, then Add a device. Type its address and
    code here.
  * An address field, filled in from `basil_server_hint`. A code field, which upper-cases what you type.
  * An LVGL keyboard under them. The panel's own IP address is shown small, for finding the device later.
  * A **Pair** button and a status line. The status line shows the server's own message ("That pairing code is
    wrong, used or expired", "Too many wrong pairing codes"), "Can't reach <address>" or the too-old-server
    message.
* **Pairing:** `POST <address>/api/basil/devices/pair` with `code`, `kind: "bulk"`, `name` (the friendly name),
  `hostname` (the ESPHome name), `hardware_id` (the MAC address) and `version` (the build time). On success it
  stores the address and key, applies the settings and runs the usual full sync.
* **Settings page:** a "Basil Server" row shows the address and the device's name, with an **Unpair** button
  (confirm first). Unpairing forgets the key on the panel and returns to the pairing screen. The device stays
  on the server until it is removed there, and the confirm dialog says so.

### Running

* **Heartbeat** every 60 s: `version`, `uptime_sec`, `item_count`, `sync_age_sec` and `last_result` (the
  footer's last error). It queues behind any request already running, since `max_concurrent_requests` is 1.
* **Config:** when the heartbeat's `config_version` differs from the one stored, the panel fetches
  `/me/config`. A changed `bulk_field` triggers a resync; a changed shopping list just applies.
* **Removed on the server:** two 401s in a row (on any call, a minute apart, to ride out a server restart) clear
  the key and show the pairing screen with "This panel was removed from Basil Server".

## 4. Security

* The pairing code is single-use, lasts 10 minutes, and wrong guesses are rate-limited, as for Capture.
* The key no longer sits in the firmware image or in the Builder's shared `secrets.yaml`. It's in the panel's
  flash and is never published over the ESPHome API.
* A Bulk never receives the MQTT broker's password.
* Plain HTTP on the LAN exposes the key exactly as much as it does today. HTTPS on port 9284 covers it, with the
  same `verify_ssl` note as now.

## 5. Tests and what can't be checked here

* **Server:** pairing with `kind: "bulk"` (no prefix, `mqtt: null`, Bulk's default settings); no kind still
  pairs a Capture; an unknown kind is refused; Bulk settings are checked and unknown keys refused; a heartbeat
  with `item_count`; migration 9007 on a database that already has Capture rows; the import test above.
* **Contract:** as above.
* **Bulk:** `tools/` tests are unaffected and still run. **The firmware can't be compiled on this Windows PC**
  (ESPHome won't install here), so the YAML is checked by reading only. You build it in the ESPHome Builder and
  flash it, and nothing is flashed from here. Things to confirm on that first build:
  * templatable `request_headers`;
  * template `text` entities with `restore_value` on the ESP32-P4;
  * `lvgl.keyboard.update` with `textarea` and `mode`, and the keyboard's `items` font;
  * `App.get_compilation_time()` still returning a `std::string`;
  * the pairing page and the taller Settings column, checked on the screen itself.

## 6. Order and branches

1. **Server**, after the session that's working there now commits its Act as and chores changes.
   `routers/admin.py` and `web/index.html` are open in that session, and this work touches both. Then
   migration 9007, `devices.py`, the pair route, the admin page and tests, released as the next minor version
   (shipped as 0.3.1, after the Act as release took 0.3.0).
2. **Contract:** `CALLS` and the pairing test, run against the released server.
3. **Bulk:** branch `bulk-pairing` and a PR rather than straight to `main`, so you can build and try it on the
   panel before it merges.
4. **Docs:** Bulk's README setup becomes "flash, boot, type the code". `secrets.example.yaml` drops the URL and
   key. This plan's status is updated.
