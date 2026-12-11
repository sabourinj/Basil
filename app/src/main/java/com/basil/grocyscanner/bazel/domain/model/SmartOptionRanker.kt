package com.basil.grocyscanner.bazel.domain.model

/**
 * Ranks locations and product groups/categories by contextual likelihood for an item
 * so compact chip rows surface the most relevant options first without endless scrolling.
 */
object SmartOptionRanker {

    private val STOP_WORDS = setOf(
        "and", "the", "for", "with", "from", "other", "dry", "goods", "fresh", "pack", "item", "items",
    )

    private val LOCATION_AFFINITY_BY_CATEGORY: Map<ItemCategory, List<String>> = mapOf(
        ItemCategory.DAIRY_EGGS to listOf("fridge", "refrigerator", "cooler", "dairy", "cold", "kitchen"),
        ItemCategory.PRODUCE to listOf("fridge", "crisper", "refrigerator", "produce", "counter", "kitchen"),
        ItemCategory.FROZEN to listOf("freezer", "deep", "chest", "frozen", "ice"),
        ItemCategory.PANTRY to listOf("pantry", "cupboard", "cabinet", "shelf", "larder", "dry", "kitchen"),
        ItemCategory.SNACKS to listOf("pantry", "snack", "cupboard", "cabinet", "counter", "kitchen"),
        ItemCategory.CONDIMENTS to listOf("fridge", "pantry", "spice", "rack", "door", "cupboard", "kitchen"),
        ItemCategory.BEVERAGES to listOf("fridge", "pantry", "drink", "beverage", "bar", "basement", "garage"),
        ItemCategory.OTHER_GROCERY to listOf("pantry", "kitchen", "fridge", "cupboard", "house"),
        ItemCategory.AA_CELLS to listOf("workshop", "battery", "batteries", "drawer", "bench", "garage", "tool"),
        ItemCategory.AAA_CELLS to listOf("workshop", "battery", "batteries", "drawer", "bench", "garage", "tool"),
        ItemCategory.NINE_VOLT to listOf("workshop", "battery", "batteries", "drawer", "bench", "garage", "tool"),
        ItemCategory.COIN_BUTTON to listOf("workshop", "battery", "batteries", "organizer", "drawer", "bench"),
        ItemCategory.LITHIUM_ION to listOf("workshop", "battery", "charger", "bench", "garage", "tool"),
        ItemCategory.C_D_CELLS to listOf("workshop", "battery", "garage", "utility", "closet", "bench"),
        ItemCategory.TOOL_PACKS to listOf("workshop", "garage", "tool", "bench", "shed", "charger"),
        ItemCategory.OTHER_BATTERY to listOf("workshop", "garage", "battery", "bench", "tool"),
    )

    private val ITEM_TO_LOCATION_HINTS: List<Pair<List<String>, List<String>>> = listOf(
        listOf("milk", "yogurt", "cheese", "butter", "cream", "egg", "eggs", "bacon", "deli", "lettuce", "spinach", "tofu", "hummus") to
            listOf("fridge", "refrigerator", "cooler", "cold"),
        listOf("ice cream", "frozen", "pizza", "nuggets", "peas", "berries", "waffles", "popsicle") to
            listOf("freezer", "deep", "chest", "frozen"),
        listOf("pasta", "rice", "flour", "sugar", "cereal", "oat", "oats", "beans", "soup", "can", "canned", "bread", "chips", "crackers", "coffee", "tea") to
            listOf("pantry", "cupboard", "cabinet", "larder", "shelf"),
        listOf("spice", "pepper", "paprika", "cumin", "oregano", "cinnamon", "salt", "seasoning", "garlic powder") to
            listOf("spice", "pantry", "rack", "cabinet"),
        listOf("soap", "shampoo", "toothpaste", "tissue", "toilet", "detergent", "bleach", "sponge", "cleaner", "trash bag") to
            listOf("bath", "laundry", "utility", "under sink", "closet", "cleaning"),
        listOf("battery", "batteries", "aa", "aaa", "cr2032", "18650", "9v", "dewalt", "makita", "milwaukee", "ryobi", "screw", "bolt", "tape", "glue") to
            listOf("workshop", "garage", "bench", "tool", "shed", "battery"),
    )

    fun rankLocations(
        itemName: String,
        brand: String = "",
        notes: String = "",
        category: ItemCategory? = null,
        zone: LocationZone? = null,
        allLocations: List<InventoryLocationOption>,
        selectedLocationId: String? = null,
        maxCount: Int = 4,
    ): List<InventoryLocationOption> {
        if (allLocations.isEmpty() || maxCount <= 0) return emptyList()
        val combinedTokens = tokenize("$itemName $brand $notes")
        val combinedLower = "$itemName $brand $notes".lowercase()

        val inferredCat = category ?: if (itemName.isNotBlank()) {
            ItemCategorizer.categorize(name = itemName, brand = brand, notes = notes).category
        } else {
            null
        }
        val effectiveZone = zone ?: inferredCat?.zone

        val directHintTargets = mutableSetOf<String>()
        ITEM_TO_LOCATION_HINTS.forEach { (triggers, targets) ->
            if (triggers.any { trigger -> combinedLower.contains(trigger) }) {
                directHintTargets += targets
            }
        }
        val categoryAffinities = inferredCat?.let { LOCATION_AFFINITY_BY_CATEGORY[it] }.orEmpty()

        val scored = allLocations.map { loc ->
            val locNameLower = loc.name.lowercase()
            val locDescLower = loc.description.lowercase()
            val locTokens = tokenize("${loc.name} ${loc.description}")

            var score = 0
            if (!selectedLocationId.isNullOrBlank() && loc.id == selectedLocationId) {
                score += 10_000
            }

            // Direct item-to-location semantic hints (e.g., milk -> fridge, frozen -> freezer)
            for (hint in directHintTargets) {
                if (locNameLower.contains(hint)) score += 90
                else if (locDescLower.contains(hint)) score += 45
            }

            // Category affinity hints
            categoryAffinities.forEachIndexed { index, affinity ->
                val weight = (55 - index * 6).coerceAtLeast(15)
                if (locNameLower.contains(affinity)) score += weight
                else if (locDescLower.contains(affinity)) score += weight / 2
            }

            // Direct token overlap between item text and location name/description
            for (token in combinedTokens) {
                if (token in locTokens) {
                    score += 65
                } else if (token.length >= 4 && locNameLower.contains(token)) {
                    score += 40
                }
            }

            // Zone alignment
            if (effectiveZone != null && loc.zoneHint == effectiveZone) {
                score += 20
            }

            // Popularity tie-breaker (bounded so semantics still win)
            score += loc.itemCount.coerceAtMost(25)

            loc to score
        }

        return scored
            .sortedWith(
                compareByDescending<Pair<InventoryLocationOption, Int>> { it.second }
                    .thenByDescending { it.first.itemCount }
                    .thenBy { it.first.name.lowercase() },
            )
            .take(maxCount)
            .map { it.first }
    }

    fun rankCategories(
        itemName: String,
        brand: String = "",
        notes: String = "",
        category: ItemCategory? = null,
        allGroups: List<InventoryCategoryOption>,
        selectedGroupId: String? = null,
        maxCount: Int = 4,
    ): List<InventoryCategoryOption> {
        if (allGroups.isEmpty() || maxCount <= 0) return emptyList()
        val combinedTokens = tokenize("$itemName $brand $notes")
        val combinedLower = "$itemName $brand $notes".lowercase()

        val inferredCat = category ?: if (itemName.isNotBlank()) {
            ItemCategorizer.categorize(name = itemName, brand = brand, notes = notes).category
        } else {
            null
        }
        val catTokens = inferredCat?.displayName?.let { tokenize(it) }.orEmpty()
        val catDisplayLower = inferredCat?.displayName?.lowercase().orEmpty()

        val scored = allGroups.map { group ->
            val groupLower = group.name.trim().lowercase()
            val groupTokens = tokenize(group.name)

            var score = 0
            if (!selectedGroupId.isNullOrBlank() && group.id == selectedGroupId) {
                score += 10_000
            }

            // Exact match on ItemCategory display name or enum ID
            if (inferredCat != null) {
                if (group.id == inferredCat.name || groupLower == catDisplayLower) {
                    score += 160
                }
                if (group.zoneHint != null && group.zoneHint == inferredCat.zone) {
                    score += 20
                }
            }

            // Group name contained inside product name/brand/notes (e.g., "Coffee" in "Ground Coffee")
            if (groupLower.length >= 3 && combinedLower.contains(groupLower)) {
                score += 120
            }

            // Token overlap with item name/brand/notes
            for (token in combinedTokens) {
                if (token in groupTokens) {
                    score += 80
                } else if (token.length >= 4 && groupLower.contains(token)) {
                    score += 50
                } else if (groupTokens.any { gt -> gt.length >= 4 && token.contains(gt) }) {
                    score += 45
                }
            }

            // Token overlap with auto-categorized ItemCategory (e.g., Dairy, Snacks, Frozen, Beverages)
            for (token in catTokens) {
                if (token in groupTokens) {
                    score += 60
                } else if (groupLower.contains(token)) {
                    score += 40
                }
            }

            // Popularity tie-breaker
            score += group.itemCount.coerceAtMost(25)

            group to score
        }

        return scored
            .sortedWith(
                compareByDescending<Pair<InventoryCategoryOption, Int>> { it.second }
                    .thenByDescending { it.first.itemCount }
                    .thenBy { it.first.name.lowercase() },
            )
            .take(maxCount)
            .map { it.first }
    }

    private fun tokenize(text: String): Set<String> {
        return text
            .lowercase()
            .split(Regex("[^a-z0-9]+"))
            .filter { it.length >= 2 && it !in STOP_WORDS }
            .toSet()
    }
}
