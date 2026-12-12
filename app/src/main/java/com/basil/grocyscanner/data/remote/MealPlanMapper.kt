package com.basil.grocyscanner.data.remote

import com.basil.grocyscanner.domain.model.MealPlanDay
import com.basil.grocyscanner.domain.model.MealPlanEntry
import com.basil.grocyscanner.domain.model.MealPlanKind
import com.basil.grocyscanner.domain.model.MealPlanSection
import com.basil.grocyscanner.domain.model.MealPlanSectionEntries
import com.basil.grocyscanner.domain.model.MealPlanWeek
import java.time.LocalDate

/** Turns Grocy's meal planner rows into a week of days, sections and readable entries. */
object MealPlanMapper {

    /** Grocy filters for the week's rows: `day>=start` and `day<=end`. */
    // The 7 days from [start], and the day before for meals left unmarked there
    fun weekFilters(start: LocalDate): List<String> =
        listOf("day>=${start.minusDays(1)}", "day<=${start.plusDays(6)}")

    fun toWeek(
        start: LocalDate,
        entries: List<GrocyMealPlanEntryDto>,
        sections: List<GrocyMealPlanSectionDto>,
        recipes: List<GrocyRecipeDto>,
        fulfillment: List<GrocyRecipeFulfillmentDto>,
        products: List<GrocyProductDto>,
        quantityUnits: List<GrocyQuantityUnitDto>,
        serverUrl: String,
    ): MealPlanWeek {
        val recipesById = recipes.associateBy { it.id }
        val missingByRecipe = fulfillment.associate { it.recipeId to it.missingProductsCount }
        val productsById = products.associateBy { it.id }
        val unitsById = quantityUnits.associateBy { it.id }
        val sectionsById = sections.associateBy { it.id }
        // Sections in Grocy's order; entries without one (or with a deleted one) go first
        val sectionOrder: (Int?) -> Int = { id ->
            val section = id?.let(sectionsById::get)
            if (section == null) Int.MIN_VALUE else (section.sortNumber ?: 0)
        }

        val byDay = entries
            .mapNotNull { dto -> runCatching { LocalDate.parse(dto.day.take(10)) }.getOrNull()?.let { it to dto } }
            .groupBy({ it.first }, { it.second })

        fun dayOf(date: LocalDate): MealPlanDay {
            val dayEntries = byDay[date].orEmpty()
            val grouped = dayEntries
                .groupBy { dto -> dto.sectionId?.takeIf { it in sectionsById } }
                .entries
                .sortedWith(compareBy({ sectionOrder(it.key) }, { it.key ?: 0 }))
                .map { (sectionId, rows) ->
                    val section = sectionId?.let(sectionsById::get)
                    MealPlanSectionEntries(
                        name = section?.name?.takeIf { it.isNotBlank() },
                        id = sectionId,
                        timeInfo = section?.timeInfo?.takeIf { it.isNotBlank() },
                        entries = rows.sortedBy { it.id }.mapNotNull { row ->
                            toEntry(row, recipesById, missingByRecipe, productsById, unitsById, serverUrl)
                        },
                    )
                }
                .filter { it.entries.isNotEmpty() }
            return MealPlanDay(date = date, sections = grouped)
        }
        val days = (0L..6L).map { offset -> dayOf(start.plusDays(offset)) }
        // The sections a meal can go in: Grocy's named ones, in its order
        val named = sections
            .filter { !it.name.isNullOrBlank() }
            .sortedWith(compareBy({ it.sortNumber ?: 0 }, { it.id }))
            .map { MealPlanSection(id = it.id, name = it.name!!.trim(), timeInfo = it.timeInfo?.takeIf { t -> t.isNotBlank() }) }
        return MealPlanWeek(start = start, days = days, sections = named, dayBefore = dayOf(start.minusDays(1)))
    }

    private fun toEntry(
        row: GrocyMealPlanEntryDto,
        recipesById: Map<Int, GrocyRecipeDto>,
        missingByRecipe: Map<Int, Int?>,
        productsById: Map<Int, GrocyProductDto>,
        unitsById: Map<Int, GrocyQuantityUnitDto>,
        serverUrl: String,
    ): MealPlanEntry? {
        val done = row.done == 1
        val day = runCatching { LocalDate.parse(row.day.take(10)) }.getOrNull()
        val aiGenerated = GrocyMapper.parseBooleanUserfield(row.userfields, GrocyMapper.USERFIELD_MEAL_AI_GENERATED)
        return when (row.type?.lowercase()) {
            "recipe" -> {
                val recipe = row.recipeId?.let(recipesById::get) ?: return null
                val servings = row.recipeServings ?: recipe.baseServings
                MealPlanEntry(
                    id = row.id,
                    kind = MealPlanKind.RECIPE,
                    title = recipe.name?.takeIf { it.isNotBlank() } ?: "Recipe #${recipe.id}",
                    detail = servings?.let { formatServings(it) },
                    imageUrl = GrocyMapper.buildRecipePictureUrl(serverUrl, recipe.pictureFileName),
                    missingCount = missingByRecipe[recipe.id],
                    done = done,
                    aiGenerated = aiGenerated,
                    day = day,
                    sectionId = row.sectionId,
                )
            }
            "product" -> {
                val product = row.productId?.let(productsById::get) ?: return null
                val amount = row.productAmount
                val unit = row.productQuId?.let(unitsById::get)
                val detail = amount?.let {
                    val unitName = when {
                        unit == null -> null
                        it == 1.0 -> unit.name
                        else -> unit.namePlural?.takeIf { plural -> plural.isNotBlank() } ?: unit.name
                    }
                    listOfNotNull(formatAmount(it), unitName).joinToString(" ")
                }
                MealPlanEntry(
                    id = row.id,
                    kind = MealPlanKind.PRODUCT,
                    title = product.name.ifBlank { "Product #${product.id}" },
                    detail = detail,
                    imageUrl = GrocyMapper.buildProductPictureUrl(serverUrl, product.pictureFileName),
                    missingCount = null,
                    done = done,
                    aiGenerated = aiGenerated,
                    day = day,
                    sectionId = row.sectionId,
                )
            }
            "note" -> {
                val note = row.note?.trim()?.takeIf { it.isNotEmpty() } ?: return null
                val userfields = row.userfields.orEmpty()
                MealPlanEntry(
                    id = row.id,
                    kind = MealPlanKind.NOTE,
                    title = note,
                    detail = null,
                    imageUrl = GrocyMapper.buildUserfilePictureUrl(
                        serverUrl,
                        userfields[GrocyMapper.USERFIELD_MEAL_PICTURE]?.toString(),
                    ),
                    missingCount = null,
                    done = done,
                    aiGenerated = aiGenerated,
                    day = day,
                    sectionId = row.sectionId,
                    instructions = userfields[GrocyMapper.USERFIELD_MEAL_INSTRUCTIONS]?.toString()?.trim()?.takeIf { it.isNotEmpty() },
                )
            }
            else -> null
        }
    }

    internal fun formatAmount(value: Double): String =
        if (value % 1.0 == 0.0) value.toLong().toString() else String.format(java.util.Locale.US, "%.2f", value).trimEnd('0').trimEnd('.')

    internal fun formatServings(value: Double): String {
        val amount = formatAmount(value)
        return if (value == 1.0) "$amount serving" else "$amount servings"
    }
}
