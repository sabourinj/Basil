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
    ): String {
        val inStock = items
            .filter { it.quantity > 0 && it.name.isNotBlank() }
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
            return "- ${item.name} (${total} ${item.unitFor(total)})"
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

        return listOf(
            "You are helping a household decide what to cook from what they already have.",
            "Suggest $count different meals that can be made mostly from the stock below.",
            "Use up the expiring items first: every suggestion should use at least one of them if any are listed,",
            "and together the suggestions should cover as many of them as is sensible.",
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
        ).joinToString("\n")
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
