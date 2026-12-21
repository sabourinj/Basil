# Per-user module permissions

Status: approved December 2026, with four levels. The server side ships in basil-server 0.4.0 (migration 9006).
Web, Android, Capture and Bulk follow.

## Levels

Each user has one level per module:

| Level | Meaning |
|---|---|
| **None** | The module is hidden in every app, and the server refuses its calls. |
| **View** | You can see it but not change it. |
| **Edit** | Day-to-day use: add and consume stock, tick off the list, cook a recipe, do a chore, add rows to a custom entity. |
| **Manage** | Edit, plus setting the module up: products, locations, units and stores; the shopping lists themselves; chore definitions; meal plan sections; deleting recipes and products; a custom entity's fields. |

* **Modules**: Stock, Shopping list, Recipes, Meal plan, Chores, Calendar, and **every custom entity**
  separately. Batteries and Equipment were modules until migration 9014 turned them into custom entities and
  chores, and Tasks until migration 9019 removed it (Chores do its job).
* **Where it's set**: Basil Server's **Users** card. Each user has an **Access** button that opens a grid with
  one row per module, and an **Admin** checkbox. A module the server has switched off isn't listed.
* **Admins** can do everything. You can't take away your own admin, and the server always keeps one.
* **New users** are not admins and get **Edit** everywhere. (Grocy made every new user an admin; basil-server's
  `DEFAULT_PERMISSIONS` is now empty.)
* **Who it applies to**: everything that signs in as a user: Web, Android, API keys and paired devices.

## Data model: migration 9006

```sql
CREATE TABLE basil_module_access (
	user_id INTEGER NOT NULL,
	module TEXT NOT NULL,    -- 'stock', 'shopping_list', 'recipes', 'meal_plan', 'chores', 'calendar',
	                         -- or 'entity:<userentities.id>' (9014 and 9019 deleted the rows of the
	                         -- modules they removed)
	access TEXT NOT NULL CHECK(access IN ('none', 'view', 'edit', 'manage')),
	PRIMARY KEY (user_id, module)
);
```

* **No row means Edit**, so new users, new custom entities and modules added later need no rows.
* **Cleanup**: triggers delete a user's or a custom entity's rows when it goes.
* **Admin** is still grocy's `ADMIN` permission row, so grocy clients see the same thing.
* **Grocy's action permissions** (`STOCK_CONSUME` and the rest) are answered from the levels: Edit on Stock
  gives every `STOCK_*` action. `USERS_*` stay grocy's.
* **Grocy-shaped writes** to `/api/users/{id}/permissions` recompute that user's levels, as on import.

## From grocy (the migration on existing data, and Import from Grocy)

Grocy lets everyone read everything, so nobody comes out with None. Admins get no rows. For everyone else:

* **A module**: Edit if the user has the module's root permission or any permission under it (`STOCK`, or only
  `STOCK_CONSUME`). Manage if they also have `MASTER_DATA_EDIT`. View otherwise. Meal plan comes from
  `RECIPES_MEALPLAN`.
* **A custom entity**: Manage with `MASTER_DATA_EDIT` (what editing one needed in grocy), View otherwise.

## Server (`services/module_access.py`)

* **Reads** are checked in one place by path (`/stock/...`, `/chores/...`) and by entity for `/objects`. The
  stock catalog (products, locations, units, barcodes) stays readable by everyone, because recipes and lists name
  products. Recipes can also be read with View on Meal plan.
* **Writes** go through the existing action checks, now answered by the levels, plus each entity's own write
  and delete level.
* **Custom entities**: lists of entities and rows leave out what the user can't see. Making a new entity stays an
  admin's job.
* **Refusals** are 403s that say what's missing: "You don't have access to change Stock".
* **API**:
  * `GET /api/basil/me/modules` returns `{"stock": "edit", "recipes": "view", "entity:3": "none", …}`, already
    combined with the server's feature flags. Clients read only this.
  * `GET` and `PUT /api/admin/users/{id}/modules` read and set a user's levels and admin (ADMIN only).
  * `module_access` is listed in `server.features`.

## Clients

All clients keep today's behaviour on a grocy server, or on a basil-server without `module_access`.

* **Web**: a tab or More entry shows only when its module isn't None; Scan also needs Stock. View hides the add,
  edit, consume, purchase and delete controls; Edit hides the setup ones.
* **Android**: the same, from the same call, on branch `module-permissions`.
* **Capture** and **Bulk**: nothing to configure. A refused scan shows the server's message instead of a generic
  error.

## Not done yet

* A warning on the Devices card when a device's user can't change Stock, since every scan would be refused.
