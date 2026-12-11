package com.basil.grocyscanner.bazel.domain.model

object ItemCategorizer {

    private val batteryBrandKeywords = listOf(
        "duracell", "energizer", "rayovac", "eneloop", "varta", "maxell",
        "panasonic", "renata", "sony murata", "murata", "eveready",
        "amazon basics battery", "kirkland battery", "dewalt", "milwaukee",
        "makita", "ryobi", "bosch", "kobalt", "craftsman", "nitecore",
        "samsung sdi", "lg chem", "molicel", "efest"
    )

    private val generalBatteryKeywords = listOf(
        "battery", "batteries", "alkaline", "nimh", "ni-mh", "nicd",
        "lithium cell", "li-ion", "lipo", "li-po", "rechargeable cell",
        "coin cell", "button cell", "volt", "1.5v", "3v", "3.7v", "9v",
        "12v", "18v", "20v", "mah", "cr2032", "cr2025", "cr2016",
        "cr123", "cr123a", "lr44", "ag13", "18650", "21700", "14500",
        "26650", "lr6", "lr03", "mn1500", "mn2400", "mn1604"
    )

    fun categorize(
        name: String,
        brand: String = "",
        rawCategories: String = "",
        notes: String = "",
        defaultGroceryThreshold: Int = 2,
        defaultBatteryThreshold: Int = 4,
    ): CategorizationResult {
        val haystack = listOf(name, brand, rawCategories, notes)
            .joinToString(" ")
            .lowercase()
            .trim()

        if (haystack.isBlank()) {
            return CategorizationResult(
                zone = LocationZone.HOUSE_GROCERIES,
                category = ItemCategory.OTHER_GROCERY,
                suggestedUnit = ItemCategory.OTHER_GROCERY.defaultUnit,
                suggestedThreshold = defaultGroceryThreshold,
                reason = "Default category (enter details to refine)",
            )
        }

        // 1. Check Workshop Battery rules first (specific cells -> general battery cues)
        detectBatteryCategory(haystack, defaultBatteryThreshold)?.let { return it }

        // 2. Check House Grocery rules
        detectGroceryCategory(haystack, defaultGroceryThreshold)?.let { return it }

        // 3. Fallback: check raw food/grocery keywords
        val hasGroceryHint = containsAny(
            haystack,
            "food", "grocery", "groceries", "organic", "nutrition", "kitchen",
            "edible", "serving", "calories", "ingredients", "bakery", "deli"
        )
        return CategorizationResult(
            zone = LocationZone.HOUSE_GROCERIES,
            category = ItemCategory.OTHER_GROCERY,
            suggestedUnit = ItemCategory.OTHER_GROCERY.defaultUnit,
            suggestedThreshold = defaultGroceryThreshold,
            reason = if (hasGroceryHint) {
                "Auto-categorized from grocery metadata"
            } else {
                "Defaulted to House · Groceries"
            },
        )
    }

    private fun detectBatteryCategory(
        haystack: String,
        defaultBatteryThreshold: Int,
    ): CategorizationResult? {
        val hasBatteryContext = containsAny(haystack, *generalBatteryKeywords.toTypedArray()) ||
            containsAny(haystack, *batteryBrandKeywords.toTypedArray()) ||
            Regex("""\b(aa|aaa|aaaa|cr\d{3,4}|lr\d{1,2}|18650|21700|9v)\b""").containsMatchIn(haystack)

        if (!hasBatteryContext) return null

        return when {
            containsAny(haystack, "cr2032", "cr2025", "cr2016", "cr1632", "cr1220", "lr44", "ag13", "357", "coin cell", "button cell", "watch battery") -> {
                CategorizationResult(
                    zone = LocationZone.WORKSHOP_BATTERIES,
                    category = ItemCategory.COIN_BUTTON,
                    suggestedUnit = "cells",
                    suggestedThreshold = 2.coerceAtLeast(defaultBatteryThreshold / 2),
                    reason = "Detected coin/button cell spec",
                )
            }

            containsAny(haystack, "18650", "21700", "14500", "26650", "cr123", "cr123a", "li-ion", "lipo", "li-po", "3.7v", "protected cell", "imr") -> {
                CategorizationResult(
                    zone = LocationZone.WORKSHOP_BATTERIES,
                    category = ItemCategory.LITHIUM_ION,
                    suggestedUnit = "cells",
                    suggestedThreshold = 2,
                    reason = "Detected cylindrical lithium / Li-Ion cell",
                )
            }

            containsAny(haystack, "18v", "20v", "40v", "60v", "m12", "m18", "lxt", "xr ", "flexvolt", "one+", "powerstack", "tool battery", "drill battery") -> {
                CategorizationResult(
                    zone = LocationZone.WORKSHOP_BATTERIES,
                    category = ItemCategory.TOOL_PACKS,
                    suggestedUnit = "packs",
                    suggestedThreshold = 1,
                    reason = "Detected cordless power tool battery pack",
                )
            }

            Regex("""\b(9v|9-volt|9 volt|6lr61|mn1604|pp3)\b""").containsMatchIn(haystack) -> {
                CategorizationResult(
                    zone = LocationZone.WORKSHOP_BATTERIES,
                    category = ItemCategory.NINE_VOLT,
                    suggestedUnit = "cells",
                    suggestedThreshold = 2,
                    reason = "Detected 9V battery cell",
                )
            }

            Regex("""\b(aaa|lr03|mn2400|triple a|triple-a)\b""").containsMatchIn(haystack) -> {
                CategorizationResult(
                    zone = LocationZone.WORKSHOP_BATTERIES,
                    category = ItemCategory.AAA_CELLS,
                    suggestedUnit = "cells",
                    suggestedThreshold = defaultBatteryThreshold,
                    reason = "Detected AAA cell format",
                )
            }

            Regex("""\b(aa|lr6|mn1500|double a|double-a)\b""").containsMatchIn(haystack) -> {
                CategorizationResult(
                    zone = LocationZone.WORKSHOP_BATTERIES,
                    category = ItemCategory.AA_CELLS,
                    suggestedUnit = "cells",
                    suggestedThreshold = defaultBatteryThreshold,
                    reason = "Detected AA cell format",
                )
            }

            Regex("""\b(c cell|d cell|c-cell|d-cell|lr14|lr20|mn1400|mn1300|c2|d2|4c|4d)\b""").containsMatchIn(haystack) -> {
                CategorizationResult(
                    zone = LocationZone.WORKSHOP_BATTERIES,
                    category = ItemCategory.C_D_CELLS,
                    suggestedUnit = "cells",
                    suggestedThreshold = 2,
                    reason = "Detected C or D battery size",
                )
            }

            else -> {
                CategorizationResult(
                    zone = LocationZone.WORKSHOP_BATTERIES,
                    category = ItemCategory.OTHER_BATTERY,
                    suggestedUnit = "cells",
                    suggestedThreshold = 2,
                    reason = "Detected workshop battery keywords",
                )
            }
        }
    }

    private fun detectGroceryCategory(
        haystack: String,
        defaultGroceryThreshold: Int,
    ): CategorizationResult? {
        return when {
            containsAny(haystack, "milk", "cheese", "yogurt", "yoghurt", "butter", "cream", "egg", "eggs", "kefir", "cheddar", "mozzarella", "oat milk", "almond milk", "dairy") -> {
                CategorizationResult(
                    zone = LocationZone.HOUSE_GROCERIES,
                    category = ItemCategory.DAIRY_EGGS,
                    suggestedUnit = "item",
                    suggestedThreshold = 1,
                    reason = "Matched Dairy & Eggs keywords",
                )
            }

            containsAny(haystack, "frozen", "ice cream", "gelato", "sorbet", "frozen pizza", "waffles", "edamame", "popsicles") -> {
                CategorizationResult(
                    zone = LocationZone.HOUSE_GROCERIES,
                    category = ItemCategory.FROZEN,
                    suggestedUnit = "box",
                    suggestedThreshold = 1,
                    reason = "Matched Frozen aisle keywords",
                )
            }

            containsAny(haystack, "apple", "banana", "tomato", "onion", "garlic", "lettuce", "spinach", "avocado", "berry", "berries", "lemon", "lime", "potato", "carrot", "broccoli", "basil", "cilantro", "fruit", "vegetable", "produce", "salad") -> {
                CategorizationResult(
                    zone = LocationZone.HOUSE_GROCERIES,
                    category = ItemCategory.PRODUCE,
                    suggestedUnit = "item",
                    suggestedThreshold = defaultGroceryThreshold,
                    reason = "Matched Fresh Produce keywords",
                )
            }

            containsAny(haystack, "coffee", "espresso", "tea", "juice", "soda", "sparkling", "seltzer", "kombucha", "water", "cola", "broth", "beverage", "drink", "latte") -> {
                CategorizationResult(
                    zone = LocationZone.HOUSE_GROCERIES,
                    category = ItemCategory.BEVERAGES,
                    suggestedUnit = "bottle",
                    suggestedThreshold = defaultGroceryThreshold,
                    reason = "Matched Beverages keywords",
                )
            }

            containsAny(haystack, "chip", "chips", "cracker", "cookie", "chocolate", "almond", "cashew", "peanut", "pretzel", "granola", "protein bar", "popcorn", "candy", "snack", "biscuit", "trail mix") -> {
                CategorizationResult(
                    zone = LocationZone.HOUSE_GROCERIES,
                    category = ItemCategory.SNACKS,
                    suggestedUnit = "pack",
                    suggestedThreshold = defaultGroceryThreshold,
                    reason = "Matched Snacks keywords",
                )
            }

            containsAny(haystack, "ketchup", "mustard", "mayo", "mayonnaise", "hot sauce", "soy sauce", "vinegar", "olive oil", "oil", "spice", "pepper", "salt", "cinnamon", "oregano", "honey", "jam", "jelly", "salsa", "dressing", "condiment", "sauce") -> {
                CategorizationResult(
                    zone = LocationZone.HOUSE_GROCERIES,
                    category = ItemCategory.CONDIMENTS,
                    suggestedUnit = "jar",
                    suggestedThreshold = 1,
                    reason = "Matched Condiments & Spices keywords",
                )
            }

            containsAny(haystack, "pasta", "spaghetti", "rice", "flour", "sugar", "oat", "oats", "cereal", "bread", "bagel", "tortilla", "bean", "beans", "lentil", "chickpea", "soup", "noodle", "quinoa", "canned", "cracker", "baking") -> {
                CategorizationResult(
                    zone = LocationZone.HOUSE_GROCERIES,
                    category = ItemCategory.PANTRY,
                    suggestedUnit = "item",
                    suggestedThreshold = defaultGroceryThreshold,
                    reason = "Matched Pantry & Dry Goods keywords",
                )
            }

            else -> null
        }
    }

    private fun containsAny(haystack: String, vararg needles: String): Boolean {
        return needles.any { needle ->
            if (needle.length <= 3 && needle.all { it.isLetterOrDigit() }) {
                Regex("""\b${Regex.escape(needle)}\b""").containsMatchIn(haystack)
            } else {
                haystack.contains(needle)
            }
        }
    }
}
