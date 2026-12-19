# Plan: sign in to a Capture's page with Basil Server

Status: **superseded.** You chose a simpler version, built in Capture PR #32:
* **Sign-in on the Pi**: a paired Pi's sign-in screen takes a Basil Server username and password itself. It
  checks them with `POST /api/admin/login` and `GET /api/admin/me` (admins only), closes that server session at
  once, and keeps its own session for 12 hours.
* **No server change**, so it works with 0.2.0 and later.
* **The trade-off**: the password reaches the Pi, over the LAN's plain HTTP, as the token always has.
* **The token** is offered only when the server can't be reached.

The hand-off design below is kept for reference, in case the password should stop reaching the Pi.

## Goal

A Capture Pi's web admin page (port 8088) is locked by one shared token in `pi/config.yaml`. Once the Pi is
paired, its page should accept Basil Server accounts instead:

* **The password never reaches the Pi.** The Pi sends you to Basil Server's own sign-in page, and the server
  sends you back with a one-time code. This works like "Sign in with…" on other sites.
* **The server decides who gets in**: users with the ADMIN permission. Removing a device on the server also
  ends access to its page.
* **The token stays as the way in when the server can't help**: an unpaired Pi, a server that's down, or a
  pairing that has broken. Those are the times you most need the page.
* **Both sign-in screens carry the Basil branding** (see "Branding" below).

Repos: basil-server (a hand-off page and two routes), basil-capture (the Pi's sign-in screen and the
exchange), and the hub's `contract/`. There's no schema change and nothing for the importer to fill.

## The flow

1. You open the Pi's page with no session. Its sign-in screen offers **Sign in with Basil Server** and, folded
   away, **Use this Pi's token**.
2. **Sign in with Basil Server** sends the browser to the server's `device-login.html?device=<id>&state=<s>`.
   `state` is random; the Pi also keeps it in a short-lived cookie.
3. On that page you sign in with your Basil account, using the same form and `POST /api/admin/login` as the
   admin page. If you're already signed in on that address, you skip this.
4. The page asks: *Sign in to Pantry Pi's page as Justin?* **Continue** calls
   `POST /api/admin/devices/{id}/login-code {state}`, which needs a session and ADMIN. The server returns a code
   and the device's registered address, and the page sends the browser to `<admin_url>auth?code=…&state=…`.
5. The Pi checks `state` against its cookie, then calls `POST /api/basil/devices/me/login {code}` with its
   device key. It gets back `{user: {id, username, display_name}}` once, starts its own session cookie and shows
   "Signed in as Justin" on the page.

## Server (basil-server)

* **`web/device-login.html`**: a small page in the admin page's style (below).
* **`POST /api/admin/devices/{id}/login-code`** (session, ADMIN):
  * It makes a 32-byte code bound to that device and user, valid for 60 seconds and usable once. It is kept in
    memory, like pairing codes.
  * It returns `{code, return_url}`.
  * `return_url` comes from the address the device itself reported (below), never from the request, so the
    page can't be used to send codes anywhere else. A device that never reported an address gets a 409 with
    "This Pi's page hasn't checked in yet."
* **`POST /api/basil/devices/me/login`** (device key) `{code}`:
  * It returns the user if the code belongs to *this* device, and a 403 otherwise.
  * It checks again that the user still has ADMIN.
* **Where the Pi's address comes from**: the heartbeat gains `admin_url` (the Pi already works out
  `http://<lan ip>:8088/` for its Scan to Pair QR code).
  * It is stored with the rest of the heartbeat in `basil_devices.status`, which is already JSON, so there's no
    new column.
  * The Capture devices card shows it as a link, which is handy on its own.
* **`/api/basil/devices/me/config`** gains `"login": true`. The Pi shows the Basil Server button only when it's
  there, so a Pi paired with 0.2.x keeps the token screen.

## Capture (the Pi's web admin)

* **Sessions**: a random cookie, kept in memory for 12 hours. Restarting the web server signs everyone out.
  Unpairing does too.
* **`/auth`**: checks `state`, exchanges the code, and starts the session. A failure goes back to the sign-in
  screen with the reason.
* **The token** still works exactly as now, folded under the Basil Server button when the Pi is paired, and
  the only option when it isn't.
* **The header** shows who is signed in, with **Sign out**.

## Branding

Both screens share the header already on the admin pages and on the README:
* **Basil**, the leaf, then the page's function in light weight and muted colour: **Server** on the server's
  page, **Capture** on the Pi's.
* Roboto, on the DeepPurple page (`#5D3A50`), with cards and buttons styled like the admin page's.

* **The server's `device-login.html`**:
  * The header, then one card. Signed out, it shows the admin page's sign-in form. Signed in, it shows the
    device's name, what it's asking ("Pantry Pi wants you to sign in to its page") and who you are.
  * Then **Continue** and **Cancel**. Cancel goes back to the Pi without a code.
  * It reuses `index.html`'s CSS: shared into `web/assets/admin.css` if that's cleaner than copying.
* **The Pi's sign-in screen**:
  * The same header, now with **Capture**. This is PR #30's header, so #30 should merge first.
  * One card holding **Sign in with Basil Server** as the main button, with the server's address under it.
  * A "Use this Pi's token" disclosure holding today's token field.
  * Unpaired, only the token field shows, with a line pointing at Scan to Pair.

## Security

* The code travels in a URL over the LAN's plain HTTP. That is acceptable because the code is single-use,
  lasts 60 seconds, and is bound to one device. Redeeming it also needs that device's key, which never leaves
  the Pi.
* `state` stops another page from signing your browser in to the Pi as someone else (login CSRF).
* The server only ever redirects to the address the device reported over its own key.
* Only ADMIN users get in, checked when the code is made and again when it's redeemed.

## Tests

* **Server**: making a code (ADMIN only, unknown device, no address yet); redeeming it (right device, wrong
  device, used twice, expired, user lost ADMIN); the heartbeat storing `admin_url`; config's `login` flag.
* **Contract**: `POST /basil/devices/me/login` added to Capture's `CALLS`, plus a pair → code → redeem test.
* **Capture**: the sign-in screen paired and unpaired; `/auth` with a bad `state`, a refused code, and a good
  one; sessions expiring and ending on unpair; the token still working.

## Order

1. Merge Capture PR #30 (header) and PR #31 (pairing).
2. Server: routes, hand-off page, tests. Release as 0.3.0.
3. Contract.
4. Capture: a new branch, `device-login`.
