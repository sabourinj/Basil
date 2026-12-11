package com.basil.grocyscanner.bazel.domain.model

object ItemCategorizer {

    fun categorize(
        name: String,
        brand: String = "",
        rawCategories: String = "",
        notes: String = "",
    ): CategorizationResult {
        val haystack = listOf(name, brand, rawCategories, notes)
            .joinToString(" ")
            .lowercase()
            .trim()

        if (haystack.isBlank()) {
            return CategorizationResult(
                category = ItemCategory.OTHER_GROCERY,
                suggestedUnit = ItemCategory.OTHER_GROCERY.defaultUnit,
                suggestedThreshold = ItemCategory.OTHER_GROCERY.defaultLowThreshold,
                reason = "Default category (enter details to refine)",
            )
        }

        // 1. Keyword rules per grocery category
        detectGroceryCategory(haystack)?.let { return it }

        // 2. Fallback: check raw food/grocery keywords
        val hasGroceryHint = containsAny(
            haystack,
            "food", "grocery", "groceries", "organic", "nutrition", "kitchen",
            "edible", "serving", "calories", "ingredients", "bakery", "deli"
        )
        return CategorizationResult(
            category = ItemCategory.OTHER_GROCERY,
            suggestedUnit = ItemCategory.OTHER_GROCERY.defaultUnit,
            suggestedThreshold = ItemCategory.OTHER_GROCERY.defaultLowThreshold,
            reason = if (hasGroceryHint) {
                "Auto-categorized from grocery metadata"
            } else {
                "Defaulted to Other Groceries"
            },
        )
    }

    private fun detectGroceryCategory(haystack: String): CategorizationResult? {
        return when {
            containsAny(haystack, "milk", "cheese", "yogurt", "yoghurt", "butter", "cream", "egg", "eggs", "kefir", "cheddar", "mozzarella", "oat milk", "almond milk", "dairy") -> {
                CategorizationResult(
                    category = ItemCategory.DAIRY_EGGS,
                    suggestedUnit = ItemCategory.DAIRY_EGGS.defaultUnit,
                    suggestedThreshold = ItemCategory.DAIRY_EGGS.defaultLowThreshold,
                    reason = "Matched Dairy & Eggs keywords",
                )
            }

            containsAny(haystack, "frozen", "ice cream", "gelato", "sorbet", "frozen pizza", "waffles", "edamame", "popsicles") -> {
                CategorizationResult(
                    category = ItemCategory.FROZEN,
                    suggestedUnit = ItemCategory.FROZEN.defaultUnit,
                    suggestedThreshold = ItemCategory.FROZEN.defaultLowThreshold,
                    reason = "Matched Frozen aisle keywords",
                )
            }

            containsAny(haystack, "apple", "banana", "tomato", "onion", "garlic", "lettuce", "spinach", "avocado", "berry", "berries", "lemon", "lime", "potato", "carrot", "broccoli", "basil", "cilantro", "fruit", "vegetable", "produce", "salad") -> {
                CategorizationResult(
                    category = ItemCategory.PRODUCE,
                    suggestedUnit = ItemCategory.PRODUCE.defaultUnit,
                    suggestedThreshold = ItemCategory.PRODUCE.defaultLowThreshold,
                    reason = "Matched Fresh Produce keywords",
                )
            }

            containsAny(haystack, "coffee", "espresso", "tea", "juice", "soda", "sparkling", "seltzer", "kombucha", "water", "cola", "broth", "beverage", "drink", "latte") -> {
                CategorizationResult(
                    category = ItemCategory.BEVERAGES,
                    suggestedUnit = ItemCategory.BEVERAGES.defaultUnit,
                    suggestedThreshold = ItemCategory.BEVERAGES.defaultLowThreshold,
                    reason = "Matched Beverages keywords",
                )
            }

            containsAny(haystack, "chip", "chips", "cracker", "cookie", "chocolate", "almond", "cashew", "peanut", "pretzel", "granola", "protein bar", "popcorn", "candy", "snack", "biscuit", "trail mix") -> {
                CategorizationResult(
                    category = ItemCategory.SNACKS,
                    suggestedUnit = ItemCategory.SNACKS.defaultUnit,
                    suggestedThreshold = ItemCategory.SNACKS.defaultLowThreshold,
                    reason = "Matched Snacks keywords",
                )
            }

            containsAny(haystack, "ketchup", "mustard", "mayo", "mayonnaise", "hot sauce", "soy sauce", "vinegar", "olive oil", "oil", "spice", "pepper", "salt", "cinnamon", "oregano", "honey", "jam", "jelly", "salsa", "dressing", "condiment", "sauce") -> {
                CategorizationResult(
                    category = ItemCategory.CONDIMENTS,
                    suggestedUnit = ItemCategory.CONDIMENTS.defaultUnit,
                    suggestedThreshold = ItemCategory.CONDIMENTS.defaultLowThreshold,
                    reason = "Matched Condiments & Spices keywords",
                )
            }

            containsAny(haystack, "pasta", "spaghetti", "rice", "flour", "sugar", "oat", "oats", "cereal", "bread", "bagel", "tortilla", "bean", "beans", "lentil", "chickpea", "soup", "noodle", "quinoa", "canned", "cracker", "baking") -> {
                CategorizationResult(
                    category = ItemCategory.PANTRY,
                    suggestedUnit = ItemCategory.PANTRY.defaultUnit,
                    suggestedThreshold = ItemCategory.PANTRY.defaultLowThreshold,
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
