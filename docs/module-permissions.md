# Plan: per-user module permissions

Status: proposed, not approved. Changes the schema (migration 9006).

## Goal

Give each user, per module, one of three levels:

| Level | Meaning |
|---|---|
| **None** | The module is hidden in every app, and the server refuses its calls. |
| **View** | You can see it but not change it. |
| **Edit** | Full use, as today. |

* **Modules**: Stock, Shopping list, Recipes, Meal plan, Chores, Tasks, Batteries, Equipment, Calendar, and
  **every custom entity** (Library and the rest) separately.
* **Where it's set**: Basil Server's **Users** card.
* **Who it applies to**: Web, Android, Capture and Bulk all follow it, through the user they sign in as. API
  keys and device keys act as their user.
* **Admins** always have Edit on everything, so an admin can't lock themselves out.

Repos:
* **basil-server**: the table, enforcement, the Users card, the importer and the API.
* **basil-web** and **basil-android**: hide modules and read-only views.
* **basil-capture** and **basil-bulk**: a refused scan says why.
* **The hub**: `contract/`.

## Today

* **Server-wide on/off**: grocy's feature flags (`GROCY_FEATURE_FLAG_STOCK` and the rest) turn modules on or off
  for the whole server. Web already builds its tabs from them.
* **Per-user actions**: grocy's `permission_hierarchy` and `user_permissions` control *actions* per user
  (`STOCK_CONSUME`, `SHOPPINGLIST_ITEMS_ADD`, `RECIPES_MEALPLAN`…). basil-server checks about 30 of these.
* **Reading is open**: grocy never limits reading, so every user can read every module.
* **Custom entities** have no permissions of their own. Editing their objects needs `MASTER_DATA_EDIT`.

After this work, a module shows for a user only when **the server flag is on _and_ the user's level isn't
None**.

## Data model: migration 9006

```sql
CREATE TABLE basil_module_access (
	user_id INTEGER NOT NULL,
	module TEXT NOT NULL,    -- 'stock', 'shopping_list', 'recipes', 'meal_plan', 'chores', 'tasks',
	                         -- 'batteries', 'equipment', 'calendar', or 'entity:<userentities.id>'
	access TEXT NOT NULL CHECK(access IN ('none', 'view', 'edit')),
	PRIMARY KEY (user_id, module)
);
```

* **No row means the default** (see the decisions below), so new users, new custom entities and modules added
  later need no rows.
* **Cleanup**: deleting a user or a custom entity deletes its rows.
* **Not grocy's tables**: grocy's tree has no view level and no per-entity rows, and squeezing ours into it is
  what CLAUDE.md says to avoid.
* **What happens to grocy's permissions**:
  * Grocy's action permissions stop deciding module access. `MASTER_DATA_EDIT` (products, locations, units)
    and the USERS permissions stay as they are.
  * The grocy-shaped `/api/users/{id}/permissions` routes keep working for grocy clients. Reads are worked out
    from the levels (Edit on Stock gives every `STOCK_*` permission). Writes are mapped back coarsely.

## Import from Grocy

Grocy lets everyone read everything, so nobody comes out with None. For each non-admin user and module:

* **Edit**, if the user has the module's root permission or any permission under it. For example `STOCK`, or
  only `STOCK_CONSUME`, both give Edit on Stock.
* **Meal plan**: Edit if the user has `RECIPES_MEALPLAN`.
* **Custom entities**: Edit if the user has `MASTER_DATA_EDIT` (what editing them needs in grocy today).
* **View** otherwise.

Admins get no rows. The importer writes rows only where the result differs from the default. Importer tests
cover each of these, plus a re-import.

## Server

* **One check**: `ctx.module(name, 'view' | 'edit')` replaces the module-level `require(...)` calls.
  * Each route is mapped to its module: `/stock/...` to Stock, `/objects/shopping_list` to Shopping list, and
    so on.
  * `/objects/userobjects` filters to the custom entities the user can see, and writes check that entity.
  * Calendar and the stock journal leave out what the user can't see.
  * None gives a 403 with "You don't have access to Recipes." Edit is needed for every write.
* **API**:
  * `GET /api/basil/me/modules` returns `{"stock": "edit", "recipes": "view", "entity:3": "none", …}`, already
    combined with the server flags. Clients read only this.
  * `GET` and `PUT /api/admin/users/{id}/modules` read and set a user's levels (ADMIN).
  * `module_access` is advertised in `server.features`.
* **Users card**: each user opens to a grid with one row per module and a None / View / Edit choice. Custom
  entities are listed under their own heading, by caption. An admin's row says "Admins can use everything" and
  has no grid.
* **Capture devices card**: warns when a device's user can't edit Stock ("Pantry Pi acts as Sam, who can't
  change stock"), because every scan would then be refused.

## Clients

All clients fall back to today's behaviour on a grocy server, or on a basil-server without `module_access`.

* **Web**:
  * A tab or More entry shows only when its module isn't None. Scan also needs Stock.
  * View hides the add, edit, consume, purchase and delete controls.
  * The levels are fetched with the rest of the start-up config.
* **Android**: the same, from the same call. The More tab and the bottom bar follow it.
* **Capture**:
  * Nothing to configure. A 403 from a scan shows "Not allowed" with the server's message on the Indicator,
    instead of a generic error.
  * Label printing needs only View on Stock.
* **Bulk**: the same as Capture for its own calls.
* **Contract**: the new routes, plus the module check on a representative read and write.

## Decisions for you

1. **Default for no row**:
   * **Edit**: everything stays as open as today until you restrict it. This is my pick, because nothing
     changes for anyone until you choose.
   * **View**: new users and new custom entities start read-only.
2. **Three levels, or two** (on/off)? Three is my pick: View is what makes a "kid can see the shopping list but
   not clear it" setup possible.
3. **Recipes and Meal plan** as two modules (my pick, since grocy splits them too), or one?

## Order

1. Server: migration, check, routes, Users card, importer and tests. Release as the next minor version (0.3.0, unless the Capture sign-in work ships first).
2. Contract.
3. Web, then Android, then Capture and Bulk. Android work goes on a branch named `module-permissions`.
