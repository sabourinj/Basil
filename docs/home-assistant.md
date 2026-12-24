# Basil on a Home Assistant dashboard

[Basil for Home Assistant](https://github.com/sabourinj/basil-ha) puts four cards on a Home Assistant dashboard:
the shopping list (tick things off, add to it), stock that's expired, overdue, due soon or low, today's meals,
and the chores due (tap **Done**). It's an integration: it reads Basil Server with its own account, so the API key
stays in Home Assistant, and it brings the cards with it.

## Setting it up

1. **Make an account for it.** On Basil Server's admin page, open **Accounts**, choose **New service**, and call
   it *Home Assistant*. Set its access per module: **None** hides a module, **View** shows it, and **Edit** also
   lets the dashboard tick off the shopping list and mark chores done. Copy its API key.
2. **Install the integration.** In **Settings › Marketplace**, add `https://github.com/sabourinj/basil-ha` as a
   custom repository, install **Basil**, and restart Home Assistant. (On a Home Assistant older than 2026.12, add
   it in HACS under **Custom repositories** as an **Integration** instead.)
3. **Connect it.** **Settings › Devices & services › Add integration › Basil**. For the server address, use
   the internal address Basil Server's admin page shows when it runs as the add-on (`http://<hostname>:9283`),
   or the address you use in the apps. Paste the key.
4. **Add the cards.** Edit a dashboard, **Add card**, and search for **Basil**: *Basil shopping list*, *Basil
   stock*, *Basil meal plan* and *Basil chores*. They find their own entities, so they need no settings.

The entities (`todo.basil_shopping_list`, `sensor.basil_due_soon`, `sensor.basil_meals_today` and the rest) work in
Home Assistant's own cards and automations too. The integration's
[README](https://github.com/sabourinj/basil-ha#readme) lists them, and every card's options.

## Why an integration and not just a card

* **The key stays out of the browser.** A card that called Basil Server itself would keep the key in the
  dashboard's settings, which anyone who can open the dashboard can read.
* **Module access holds.** The account's levels decide what Home Assistant gets at all, and the to-do lists only
  take changes when the account has Edit.
* **Not the grocy integration.** Home Assistant's grocy integration reads grocy's API, which Basil Server
  speaks, but it knows nothing of Basil's module access, school meals or paused chores. Basil's cards also match
  Basil's look.
