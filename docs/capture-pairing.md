# Plan: pair Capture devices with Basil Server

Status: proposal, nothing built. Needs a yes on the schema change (migration 9004) before work starts.

## Goal

Today every Capture Pi is set up by hand: `pi/config.yaml` holds a grocy URL and API key, the MQTT broker's
address and password, and the scan behaviour. Every display holds the broker password too, and every Pi and
display uses the same fixed `basil/capture/...` topics, so a second Capture would clash with the first.

After this work:

* **The MQTT broker stays the user's own service** (HA's Mosquitto or anything else). Basil Server doesn't run
  one. The user enters its address and credentials once, on the server's admin page.
* **A Capture pairs itself when it boots.** An unpaired Pi waits for a pairing code. The user shows one on the
  server's admin page and scans it with the Capture's own barcode scanner. Nothing is typed on the Pi.
* **Each Capture is a device on the server**, with its own revocable API key, its own settings, its own MQTT
  topic prefix and its own status. Several Captures (pantry, fridge, garage) work side by side.
* **Capture still works against a grocy server** with a hand-written `config.yaml`, as now.

Capture's display code also shrinks to the SenseCAP Indicator: the reTerminal is basil-bulk's now (step 1).

## 1. basil-capture: drop the reTerminal

Separate from pairing, and first, so the pairing work only touches one display.

* Delete `hmi/basil-capture-reterminal.yaml`, `hardware-reterminal.yaml`, `mode-reterminal.yaml` and
  `mode-control-reterminal.yaml`. Simplify `hmi/basil-hmi.yaml` to the Indicator (the `device` substitution and
  the packages it picks).
* Remove the reTerminal from `pi/config.example.yaml` (its availability topic), `pi/basil_capture/display.py`,
  `pi/web_admin.py` and `README.md`.
* Hub: the deploy skill's Capture firmware line loses "or `-s device reterminal`" (Bulk's own reTerminal line
  stays).

## 2. Server: MQTT broker settings

An **MQTT broker** card on the admin page: host, port, username, password, and TLS on or off.

* Saved in `data/basil-settings.json` next to the label printer settings, through `save_server_settings`. No
  schema change.
* The password is write-only: the page shows "set" and a Change button, never the value.
* A **Test** button connects, subscribes and disconnects, and reports success or the broker's error (bad
  password, refused, unreachable). This adds `paho-mqtt` to the server's dependencies. The server does nothing
  else with MQTT.
* Routes: `GET/PUT /api/admin/mqtt` and `POST /api/admin/mqtt/test`.

## 3. Server: devices and pairing

### Admin page: a Devices card

* **Add a Capture** shows a QR code and the same code as text: `basilpair:<server address>/<code>`. The code is 8
  characters (Crockford base32, no 0/O or 1/I confusion), single-use, and good for 10 minutes. The page asks which
  address to put in it (the local address by default, since the Pi is on the LAN). Pending codes live in memory: a
  restart only cancels them.
* Each device is a row: name, online or offline (last heartbeat under 3 minutes ago), version, last scan, queue
  depth, scanner connected or not.
* Editing a device sets: name, the user it acts as (default: the admin who paired it; its stock changes show
  under that user), topic prefix, and its scan settings (consume amount, spoil on consume, shopping list and
  amount, result time, timeouts, beeps).
* **Remove** revokes the device's API key and deletes it. The Pi notices on its next call and goes back to
  unpaired.
* For a paired Capture, the card shows the ESPHome substitutions its Indicator needs (its topic prefix), ready to
  paste.

### Device API (`/api/basil/devices/...`)

| Route | Auth | Does |
|---|---|---|
| `POST /api/basil/devices/pair` | a pairing code | Body: code, kind (`capture`), hardware id, hostname, version. Makes the device and its API key. Returns the device id, the key and its config. Rate-limited; a used or expired code is refused. |
| `GET /api/basil/devices/me/config` | the device's key | The device's settings, its topic prefix, the broker settings (password included), and `config_version`. |
| `POST /api/basil/devices/me/heartbeat` | the device's key | Every 60 s: version, scanner connected, last scan time and result, queue depth. Returns `config_version`, so the Pi refetches config when it changed. |

The device's key is an ordinary grocy API key (in `api_keys`, tied to its user), so the Pi keeps calling the same
grocy endpoints it calls today.

The server advertises `device_pairing` in `server.features` of `/api/system/info`.

### Topic prefixes

Each Capture gets its own prefix, and every topic it uses hangs off it (`<prefix>/status`,
`<prefix>/availability`, `<prefix>/undo` and so on).

* The first Capture paired gets `basil/capture`, today's prefix, so the existing Pi, Indicator and HA entities
  carry on unchanged.
* Later ones get `basil/<slug of its name>`, e.g. `basil/fridge`. Not nested under `basil/capture/`, so wildcard
  subscriptions to one device never catch another's.
* The prefix is editable, and must be unique.
* HA discovery ids include the device, so two Captures make two HA devices.
* An Indicator is tied to its Pi by the prefix in its substitutions. The Indicator still gets the broker
  credentials from its ESPHome `secrets.yaml`: those are compiled into the firmware, and the server can't reach
  them.

## 4. Schema: migration 9004

```sql
CREATE TABLE basil_devices (
	id INTEGER NOT NULL PRIMARY KEY AUTOINCREMENT UNIQUE,
	name TEXT NOT NULL,
	kind TEXT NOT NULL CHECK (kind IN ('capture')),   -- 'bulk' later
	api_key_id INTEGER,                                -- api_keys.id; the key is revoked when the device is removed
	user_id INTEGER NOT NULL,                          -- whom it acts as
	topic_prefix TEXT NOT NULL UNIQUE,
	settings TEXT NOT NULL DEFAULT '{}',               -- JSON: consume amount, shopping list, timeouts, beeps
	config_version INTEGER NOT NULL DEFAULT 1,
	hardware_id TEXT,
	version TEXT,
	status TEXT,                                       -- JSON from the last heartbeat
	last_seen DATETIME,
	row_created_timestamp DATETIME DEFAULT (datetime('now', 'localtime'))
);
```

**Import from Grocy:** grocy has no devices, so there's nothing to fill. An import replaces the database, which
empties this table and (as today) drops API keys, so devices have to pair again afterwards. Each Pi sees its key
refused, shows "unpaired" and waits for a new code. The importer tests check that the table exists and is empty
after an import. If the "keep an existing key" import option gets built, devices could survive an import too.

## 5. Capture (the Pi)

* **Boot:** with no `pi/state/device.json` and no grocy section in `config.yaml`, the Pi is unpaired. The
  Indicator can't show anything yet (the Pi has no broker), so the Pi beeps an "unpaired" pattern on SSI
  scanners, and its web admin page (port 8088) says "Not paired: scan a pairing code from Basil Server". The
  page also takes a code typed by hand.
* **Pairing:** a scan starting with `basilpair:` is checked before `reject_patterns` and never sent to the
  pantry. The Pi calls `pair`, writes `pi/state/device.json` (server address, device id, key, last config; mode
  0600, gitignored), and starts normally. A paired Pi only accepts a new code from the web admin page (Re-pair),
  so a stray scan can't move it to another server.
* **Running:** settings and broker come from the server's config. The last config is kept in `device.json`, so
  the Pi starts with the server down and queues scans as it does today. A heartbeat every 60 s, and a config
  refetch when `config_version` changes, so edits on the server apply within a minute.
* **Unpaired by the server:** a 401 on its key sends the Pi back to unpaired (after a retry, to ride out a
  restart).
* **`config.yaml` shrinks** to what is the Pi's own: scanner mode and device path, and the web admin token.
  Its grocy and mqtt sections still work and win when present (a grocy server, or anyone who prefers it).
* **Upgrading today's Pi:** after the update it still runs from `config.yaml`. To move it over, remove the grocy
  and mqtt sections (or press "Pair with Basil Server" on the web admin page) and scan a code. It gets
  `basil/capture`, so its Indicator needs no change.

## 6. Security

* The pairing code is the only secret the Pi needs, it works once, and it expires in 10 minutes.
* The broker password goes to paired devices only, over the server's address. On plain HTTP on the LAN that's
  the same exposure the grocy key has today; HTTPS (port 9284) covers it.
* Each device has its own key, so removing one Pi doesn't touch the others. The broker credentials are shared.
  A user who wants a broker user per device sets that up on their broker; a per-device broker username and
  password override on the device can come later.

## 7. Tests

* Server: MQTT settings round trip with the password never returned; the test button against a fake broker; pair
  with a good code, a used code and an expired code; the rate limit; config and heartbeat only with the device's
  own key; remove revokes the key; first device gets `basil/capture` and unique prefixes after that; `device_pairing`
  is listed; migration 9004; importer leaves the table empty.
* Contract: add pair, config and heartbeat to Capture's `CALLS`.
* Capture: the `basilpair:` scan path (paired and unpaired), `device.json` written and read, starting from cached
  config with the server down, 401 back to unpaired, `config.yaml` winning over the server, topics built from the
  prefix.

## 8. Order

1. basil-capture: drop the reTerminal (branch `indicator-only`, PR).
2. basil-server: broker card, devices, pairing, migration 9004 (minor release, 0.2.0).
3. Hub: contract `CALLS`, run it.
4. basil-capture: pairing (branch `device-pairing`, PR).
5. Docs: Capture README setup becomes "flash, boot, scan the code"; HMI notes for the prefix substitution.

Later, separately: Bulk pairs the same way (`kind = 'bulk'`), and the Indicator could take its prefix from the Pi
instead of firmware.
