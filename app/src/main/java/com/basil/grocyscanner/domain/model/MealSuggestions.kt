package com.basil.grocyscanner.domain.model

import com.squareup.moshi.Moshi
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import java.time.LocalDate

/** A meal Gemini thinks can be made from what's in stock. */
data class MealSuggestion(
    val title: String,
    // One line: what it is and why now
    val summary: String = "",
    // Stock it uses, by name; the expiring ones also appear in [usesExpiring]
    val uses: List<String> = emptyList(),
    val usesExpiring: List<String> = emptyList(),
    // What it needs that isn't in stock
    val missing: List<String> = emptyList(),
    val steps: List<String> = emptyList(),
) {
    /**
     * What goes in the meal plan entry's Instructions: what it is, what it uses and still
     * needs, then the steps. The dish name is the entry's note.
     */
    fun asInstructions(): String = buildList {
        if (summary.isNotBlank()) add(summary)
        if (uses.isNotEmpty()) add("Uses: ${uses.joinToString()}")
        if (missing.isNotEmpty()) add("Also needs: ${missing.joinToString()}")
        if (steps.isNotEmpty()) {
            if (isNotEmpty()) add("")
            steps.forEachIndexed { index, step -> add("${index + 1}. $step") }
        }
    }.joinToString("\n")
}

/**
 * What the meal ideas are for, asked before Gemini is: which meal ("Dinner"), who's eating
 * ("Kids") and anything else to bear in mind ("quick, no nuts").
 */
data class MealRequest(
    val meal: String,
    val eaters: String = EVERYONE,
    val note: String = "",
) {
    /** "Kids · Dinner", or just "Dinner" for everyone. */
    val label: String
        get() = listOf(eaters.takeIf { it != EVERYONE }.orEmpty(), meal).filter { it.isNotBlank() }.joinToString(" · ")

    companion object {
        const val EVERYONE = "Everyone"
        val MEALS = listOf("Breakfast", "Lunch", "Dinner", "Snack", "Dessert")
        val EATERS = listOf(EVERYONE, "Kids", "Adults")

        /**
         * The question already answered for one of Grocy's sections: "Dinner" is everyone's
         * dinner, "Kids Breakfast" the kids' breakfast, and any other name is its own meal.
         * [previous] keeps its note, and who's eating when the section doesn't say.
         */
        fun forSection(section: String, previous: MealRequest? = null): MealRequest {
            val name = section.trim()
            val note = previous?.note.orEmpty()
            fun meal(text: String) = MEALS.firstOrNull { it.equals(text.trim(), ignoreCase = true) }
            meal(name)?.let { return MealRequest(meal = it, eaters = EVERYONE, note = note) }
            val first = name.substringBefore(' ')
            val eater = EATERS.firstOrNull { it != EVERYONE && it.trimEnd('s').equals(first.trimEnd('s'), ignoreCase = true) }
            val rest = meal(name.substringAfter(' ', ""))
            if (eater != null && rest != null) return MealRequest(meal = rest, eaters = eater, note = note)
            return MealRequest(meal = name, eaters = previous?.eaters ?: EVERYONE, note = note)
        }

        /** The meal it's likely time to plan: breakfast in the morning, lunch midday, then dinner. */
        fun mealFor(time: java.time.LocalTime): String = when {
            time.isBefore(java.time.LocalTime.of(10, 30)) -> "Breakfast"
            time.isBefore(java.time.LocalTime.of(14, 30)) -> "Lunch"
            else -> "Dinner"
        }
    }
}

object MealSuggestions {
    const val DEFAULT_COUNT = 4

    // What Basil sends: enough to cook from, without flooding the prompt
    private const val MAX_ITEMS = 150

    /**
     * The Gemini prompt: what's in stock, the soon-to-expire items called out, and the JSON
     * shape to answer in. Items without a name or stock are left out.
     */
    fun buildPrompt(
        items: List<InventoryItem>,
        expiringSoonDays: Int,
        today: LocalDate = LocalDate.now(),
        count: Int = DEFAULT_COUNT,
        request: MealRequest? = null,
    ): String {
        val inStock = items
            .filter { it.quantity > 0 && it.name.isNotBlank() }
            // A leftover past its date is thrown out, not cooked with
            .filterNot { it.leftover && (daysLeft(it, today) ?: 0) < 0 }
            .groupBy { it.productKey }
            .values
            .map { rows -> rows.minByOrNull { daysLeft(it, today) ?: Int.MAX_VALUE } ?: rows.first() }
        val expiring = inStock
            .mapNotNull { item -> daysLeft(item, today)?.takeIf { it <= expiringSoonDays }?.let { item to it } }
            .sortedBy { it.second }
        val expiringKeys = expiring.map { it.first.productKey }.toSet()
        val others = inStock.filter { it.productKey !in expiringKeys }.sortedBy { it.name.lowercase() }

        fun line(item: InventoryItem): String {
            val total = if (item.productQuantity >= 0) item.productQuantity else item.quantity
            val leftover = if (item.leftover) ", a cooked leftover" else ""
            return "- ${item.name} (${total} ${item.unitFor(total)}$leftover)"
        }
        val leftoverLines = if (inStock.any { it.leftover }) {
            listOf(
                "Items marked as a cooked leftover are dishes already made: suggest eating them up first,",
                "warmed up as they are or with a simple side from stock, rather than as raw ingredients.",
            )
        } else {
            emptyList()
        }

        val expiringLines = expiring.take(MAX_ITEMS).joinToString("\n") { (item, days) ->
            val due = when {
                days < 0 -> "expired ${-days} days ago"
                days == 0 -> "due today"
                days == 1 -> "due tomorrow"
                else -> "due in $days days"
            }
            "${line(item)}, $due"
        }
        val otherLines = others.take((MAX_ITEMS - expiring.size).coerceAtLeast(0)).joinToString("\n") { line(it) }

        return (listOf(
            "You are helping a household decide what to cook from what they already have.",
            "Suggest $count different meals that can be made mostly from the stock below.",
        ) + requestLines(request) + listOf(
            "Use up the expiring items first: every suggestion should use at least one of them if any are listed,",
            "and together the suggestions should cover as many of them as is sensible.",
        ) + leftoverLines + listOf(
            "Assume basic pantry staples (salt, pepper, cooking oil, water) are available.",
            "Keep the missing ingredients to a short list, and none at all where you can.",
            "Ignore non-food items. Don't suggest using expired items that would be unsafe to eat.",
            "",
            "Expiring soon or already expired:",
            expiringLines.ifBlank { "(none)" },
            "",
            "Everything else in stock:",
            otherLines.ifBlank { "(none)" },
            "",
            "Answer only with JSON in exactly this shape:",
            """{"suggestions": [{""",
            """  "title": "short dish name",""",
            """  "summary": "one sentence: what it is and which expiring items it uses up",""",
            """  "uses": ["stock item names exactly as listed above"],""",
            """  "uses_expiring": ["the expiring item names it uses, exactly as listed above"],""",
            """  "missing": ["ingredients not in stock"],""",
            """  "steps": ["3 to 5 short steps"]""",
            """}]}""",
        )).joinToString("\n")
    }

    // Which meal, for whom: a kids' dinner isn't a breakfast
    private fun requestLines(request: MealRequest?): List<String> {
        if (request == null) return emptyList()
        val meal = request.meal.trim().ifBlank { return emptyList() }
        val eaters = when (request.eaters.trim().lowercase()) {
            "", MealRequest.EVERYONE.lowercase() -> "the whole household"
            "kids" -> "kids"
            "adults" -> "adults"
            else -> request.eaters.trim()
        }
        return buildList {
            add("They're planning ${meal.lowercase()} for $eaters.")
            add("Every suggestion must suit that: a real ${meal.lowercase()} dish, at the size and effort that meal usually takes.")
            when (eaters) {
                "kids" -> add("Make them kid-friendly: familiar flavours, mild rather than spicy, easy to eat.")
                "adults" -> add("They can be more grown-up in flavour; no need to keep them kid-friendly.")
            }
            request.note.trim().takeIf { it.isNotEmpty() }?.let { add("Also keep this in mind: $it") }
        }
    }

    private fun daysLeft(item: InventoryItem, today: LocalDate): Int? {
        val iso = ExpirationHelper.normalizeIsoDate(item.bestBeforeDate) ?: return null
        val date = runCatching { LocalDate.parse(iso) }.getOrNull() ?: return null
        return java.time.temporal.ChronoUnit.DAYS.between(today, date).toInt()
    }

    private class Reply(val suggestions: List<ReplyItem>? = null)

    private class ReplyItem(
        val title: String? = null,
        val summary: String? = null,
        val uses: List<String>? = null,
        @com.squareup.moshi.Json(name = "uses_expiring") val usesExpiring: List<String>? = null,
        val missing: List<String>? = null,
        val steps: List<String>? = null,
    )

    private val adapter by lazy {
        Moshi.Builder().addLast(KotlinJsonAdapterFactory()).build().adapter(Reply::class.java)
    }

    /** Gemini's reply as suggestions; ones without a title, or repeating one, are dropped. Throws on a reply that isn't the JSON asked for. */
    fun parse(json: String): List<MealSuggestion> {
        val reply = adapter.fromJson(json.trim().removePrefix("```json").removePrefix("```").removeSuffix("```"))
            ?: throw IllegalArgumentException("Empty reply")
        fun List<String>?.clean() = orEmpty().map { it.trim() }.filter { it.isNotEmpty() }
        return reply.suggestions.orEmpty().mapNotNull { s ->
            val title = s.title?.trim()?.takeIf { it.isNotEmpty() } ?: return@mapNotNull null
            MealSuggestion(
                title = title,
                summary = s.summary?.trim().orEmpty(),
                uses = s.uses.clean(),
                usesExpiring = s.usesExpiring.clean(),
                missing = s.missing.clean(),
                steps = s.steps.clean(),
            )
        }
            // The title is how the list and "Planned" tell them apart
            .distinctBy { it.title.lowercase() }
    }
}
