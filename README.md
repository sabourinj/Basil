# Basil <img width="32" alt="basil_logo" src="https://github.com/user-attachments/assets/d08b078c-a572-430e-9b5a-a40157d0da66" />
### *A fast Grocy companion for Android: scan, check stock, plan meals and shop, from a phone or a dedicated scanner.*

**Basil** is a front-end for the self-hosted [Grocy](https://grocy.info/) home inventory server, built around scanning. Grocy's web interface is powerful, but it's awkward on a small screen with a box of groceries in your other hand. Basil puts the everyday jobs one tap away: scan items in and out, see what's in the cupboard, plan the week's dinners and keep the shopping list.

It runs on any Android phone using the camera, and on scanner devices (PDAs) with a built-in barcode reader, where it listens to the scanner at the OS level and gives haptic feedback so you can keep your eyes on the shelf.

---

## 🖼️ Screenshots

| Scan | Stock | Product |
|:---:|:---:|:---:|
| <img alt="A purchase scan of a loaf of bread, with the result card and its countdown ring" src="docs/screenshots/scan.png" width="250" /> | <img alt="The Stock tab: location totals, filters and products with photos" src="docs/screenshots/stock.png" width="250" /> | <img alt="A product's quick card with Print, Open, Shop and Code actions" src="docs/screenshots/product.png" width="250" /> |

| Plan | Shop | Settings |
|:---:|:---:|:---:|
| <img alt="The weekly meal plan with dish pictures and Gemini meal ideas" src="docs/screenshots/plan.png" width="250" /> | <img alt="The shopping list grouped by product group" src="docs/screenshots/shop.png" width="250" /> | <img alt="The Scanning section of Settings" src="docs/screenshots/settings.png" width="250" /> |

---

## ✨ Key Features

Basil has four tabs (**Scan**, **Stock**, **Plan** and **Shop**) with Settings behind the gear.

### 📷 Scan
* **Purchase or Consume:** Pick a mode and scan. Purchases only ask for a due date when the product needs one and Grocy has no default. Consumes follow Grocy's own rules, and can be undone.
* **Result card:** Each scan shows the product's photo and new stock level, with quick actions: **Quantity**, **Print** a label, **Open**, and **Link** a single item's barcode to a multipack. A ring around the close button counts down until the scanner is ready again (Settings › *Result stays on screen*).
* **Transfer mode:** The arrow button in the header moves scanned items to a location you pick.
* **Unknown barcodes:** Settings › *Look up unknown barcodes* picks who looks them up:
    * **Basil** searches Open Food Facts, Open Products Facts and UPCitemdb, then creates the product in Grocy.
    * **Grocy** uses Grocy's own external lookup. New products get the "Presets for new products" of the Grocy user the API key belongs to (Grocy keeps these per user).
    * **No** turns lookups off.
* **Product photos:** If the lookup has no picture, Basil offers to take one. Pictures upload to Grocy in the background, so a slow connection never holds up the next scan.
* **Gemini (optional):** With a Gemini API key, Basil can suggest a product's price, due date and storage location from its name.

### 📦 Stock
* Search with suggestions as you type, including out-of-stock products.
* Location tiles with item counts, plus filters for in stock / all, low stock and product group.
* Each product shows its photo, location, group, *Opened*, *Low stock* and *Expires* tags, and a bar showing how close it is to its due date.
* Tap a product for its **quick card**: **Print**, **Open**, add to the shopping list (**Shop**), show its Grocycode (**Code**), change the amount with − / +, or **Edit product**.
* **Stock audit** (header button) deals out your stock one card at a time: swipe each one *still here* or *gone*. Nothing changes in Grocy until you review the gone pile at the end. What's left ticked is then consumed, so it stays in Grocy's history.

### 🍽️ Plan
* The week's meal plan from Grocy, day by day, with **Done** marks.
* **What can I make?** asks Gemini for meal ideas from your stock, using what's expiring first. Its dish picture and instructions are stored in Grocy (userfiles, plus the meal plan's *picture* and *instructions* userfields), so every device sees them.

### 🛒 Shop
* Grocy's shopping list, grouped by product group, with photos and how many are in stock.
* **Add item**, **Add low stock**, **Clear done** and **Notes**.
* **Low Stock** and **Expiring Soon** sections, each with **Add to List**.
* The Shop tab's badge counts the items still on the list.

### 🔔 Notifications
* **Low stock:** when a product drops below its minimum stock, plus a 12-hour digest.
* **Expiring soon:** with product photos, for items that are expired or due within the number of days you choose.

### 📱 Built for scanning
* **Hardware scanners:** PDAs and other scanner devices send scans straight to Basil.
* **USB & Bluetooth scanners:** Any scanner in keyboard mode works with no setup, even on a device without a camera.
* **Phone camera:** Reads UPC/EAN, Code 128/39/93, ITF, QR and Data Matrix (including Grocycodes). Either volume button can work as the trigger.
* **Scan only:** For a dedicated scanner, Basil can show just the Scan screen, with no tab bar. Settings stays behind the gear.
* **Haptics & sounds:** A short pulse for success, a double pulse for an error, a triple pulse when Basil needs input. Each can be switched off.
* **Dark plum theme:** High-contrast and easy on the eyes on bright industrial displays and dim kitchens alike.

---

## 🛠 Setup & Configuration

Basil runs on Android 13 or newer.

### 1. Connect to Grocy
Basil uses a zero-config setup. Create an API key in Grocy and scan its QR code with Basil. You can also make your own QR code: the Grocy URL and the API key separated by a pipe (`|`), e.g. `https://grocy.yourdomain.com/api|your_secret_api_key_here`.

Settings › Grocy shows the server, the last four characters of the API key and the Grocy user it belongs to, so you can check which key a device is using.

💡 If a device is shared, create a Grocy user just for it (e.g. "Basil") and make the API key under that user. Grocy's journals then show "Basil" rather than whoever set it up. Remember that Grocy's "Presets for new products" belong to that user too.

### 2. First-run questions
* **How will you scan?** Camera or barcode scanner. On a scanner device, or with a USB scanner plugged in, you can just scan something and Basil picks *Barcode scanner* for you. Devices without a camera skip this question.
* **Is this a dedicated scanner?** If you scan with a barcode scanner, Basil asks whether to show **Scan only** or **Everything**.
* **Gemini (optional):** Paste or scan a Gemini API key for product suggestions and meal ideas, or skip it.

Each of these can be changed later in Settings.

### 3. Scanner intent configuration (scanner devices only)
Skip this if you scan with the camera or a USB/Bluetooth scanner. For the built-in reader, set your PDA's "Scanner" or "DataWedge" app to output:
* **Intent Action:** `com.basil.grocyscanner.SCAN`
* **Intent Delivery:** `Broadcast Intent`
* **String Extra:** `barcode_data` *(the complete UPC including the check digit, with no prefix, suffix or spaces)*

💡 You may want to turn off barcode formats you don't use to avoid false scans: many packages carry QR or Data Matrix codes for other purposes. If you print Grocycodes or your own QR / Data Matrix labels, keep those formats on. Basil reads them.

### 4. USB / Bluetooth scanners (keyboard mode)
No intent setup needed. This also works for scanner devices set to keystroke output. Set the scanner to keyboard (HID) mode with an **Enter** (or Tab) suffix, and scan. Basil tells a scanner from someone typing by speed: the whole code must arrive with less than 50 ms between characters. While a text field is open (a quantity, a date), keys go to the field as usual. If scans are ignored, check that the scanner has no slow "inter-character delay" and sends Enter after each code.

### 5. Device location (optional)
By default (**Item defaults**), Grocy decides where stock goes and comes from. In **Settings › Device location** you can tell Basil where *this device* is, e.g. a scanner by the garage freezer:
* **Purchases** go into that location. Only the stock entry is affected: products' default locations in Grocy are left alone.
* **Consumes** come from that location when it holds enough of the item. If it doesn't, Grocy picks as usual, and the result says where it came from.

If the location is a freezer, purchases use the product's *days after freezing* as their due date when it has one, as Grocy's own purchase page does. If the location is deleted in Grocy, Basil falls back to item defaults and says so in Settings.

### 6. Kiosk / always-on screens (optional)
For a wall-mounted or fridge-side screen that should always show Basil:
* **Home app:** In Android's **Settings › Apps › Default apps › Home app**, pick **Basil**. It then opens on startup and whenever Home is pressed. While it's the Home app, Basil's Settings has **Change Home app** and **Android settings** buttons.
* **Screen timeout:** **Settings › Screen timeout** keeps the screen on for 5, 10 or 30 minutes or an hour after the last touch or scan, or **Never** turns it off, without changing the device's own setting.
* **Screen orientation:** Portrait, Landscape or Auto.
* **App pinning (optional):** Turn on Android's **Settings › Security › App pinning** to keep Basil on screen until it's unpinned.

---

## 💻 Technical Architecture

* **Language:** Kotlin 2.x
* **UI:** Jetpack Compose with Material 3 (MVVM)
* **Networking:** Retrofit 2 + OkHttp 4, with Gson and Moshi
* **Background work:** WorkManager (picture uploads, product enrichment, notifications)
* **Storage:** DataStore preferences
* **Images:** Coil
* **Camera scanning:** CameraX + ML Kit barcode scanning (bundled, so it works without Google Play Services)
* **AI:** Google Gemini via the Google AI client SDK (optional)

### API implementation
Basil talks to the [Grocy REST API](https://demo.grocy.info/api). Key endpoints include:
* `/stock/products/by-barcode/{barcode}`: barcode resolution.
* `/stock/barcodes/external-lookup/{barcode}?add=true`: Grocy's own lookup, which creates the product.
* `/stock/products/{productId}/add` and `/consume`: purchases and consumes.
* `/stock/products/{productId}/entries`: per-entry due dates and amounts.
* `/objects/meal_plan`, `/objects/shopping_list`: the Plan and Shop tabs.
* `/files/{group}/{fileName}`: product photos and meal-plan pictures.

### Building
* `./gradlew assembleDebug` builds the debug app (installs as `com.basil.grocyscanner.dev`, beside a release build).
* `./gradlew assembleFast` builds the same app without the debugger attached. It's much faster on low-powered scanner devices, and is what to test with there.

---

## 🤝 Contributing & Open Source
Basil is open source because the self-hosting community thrives on shared tools.

1.  **Fork** the repository.
2.  **Create** a feature branch (`git checkout -b feature/AmazingFeature`).
3.  **Commit** your changes (`git commit -m 'Add some AmazingFeature'`).
4.  **Push** to the branch (`git push origin feature/AmazingFeature`).
5.  **Open** a Pull Request.

## 📜 License
Distributed under the **MIT License**. See `LICENSE` for more information.

---
*Developed with ❤️ in Massachusetts by Justin Sabourin for the <a href="https://grocy.info/">Grocy Community</a>.*
