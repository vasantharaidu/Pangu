package com.example.util

import com.example.data.model.EXPENSE_CATEGORIES

data class SmartCategorySuggestion(
    val category: String,
    val confidence: String, // "HISTORY" | "KEYWORD"
    val matchedTerm: String
)

/**
 * Offline, zero-latency smart expense categorization engine.
 * Priority:
 * 1. Exact/partial match against recent expenses in the same group (learns your habits).
 * 2. Curated Indian & global keyword matcher aligned with [EXPENSE_CATEGORIES].
 */
object SmartCategoryEngine {

    private val CATEGORY_KEYWORDS: List<Pair<String, List<String>>> = listOf(
        "Dining & Chai" to listOf(
            "tea", "chai", "coffee", "cafe", "hotel", "restaurant", "biryani", "biriyani",
            "food", "snack", "snacks", "bakery", "juice", "swiggy", "zomato", "pizza",
            "burger", "tiffin", "mess", "canteen", "dinner", "lunch", "breakfast",
            "dosa", "idli", "parotta", "shawarma", "ice cream", "sweet", "dominos", "kfc"
        ),
        "Groceries" to listOf(
            "mart", "d-mart", "dmart", "grocery", "groceries", "supermarket", "vegetable",
            "veggie", "veg", "milk", "dairy", "curd", "egg", "eggs", "bread", "rice",
            "oil", "nilgiris", "bigbasket", "blinkit", "zepto", "instamart", "kirana",
            "provision", "provisions", "fruits", "fruit", "meat", "chicken", "fish", "mutton",
            "ration", "water can", "bubble top", "bisleri"
        ),
        "Travel & Auto" to listOf(
            "petrol", "diesel", "fuel", "gas station", "uber", "ola", "rapido", "auto",
            "cab", "taxi", "metro", "bus", "train", "irctc", "flight", "ticket", "parking",
            "toll", "fastag", "redbus", "bike", "service", "puncture", "commute", "trip"
        ),
        "Bills & Wi-Fi" to listOf(
            "wifi", "wi-fi", "broadband", "internet", "fiber", "jio", "airtel", "vi",
            "bsnl", "recharge", "mobile", "phone", "bill", "act", "hathway", "netflix",
            "hotstar", "prime", "spotify", "subscription", "dth", "tata play", "cable", "ott"
        ),
        "Rent & Utilities" to listOf(
            "rent", "lease", "pg", "hostel", "maintenance", "flat", "apartment", "deposit",
            "eb", "tneb", "electric", "electricity", "bescom", "power", "water", "gas",
            "cylinder", "lpg", "indane", "hp gas", "bharat gas", "maid", "cook", "laundry",
            "cleaning", "housekeeping", "brokerage"
        ),
        "Shopping" to listOf(
            "amazon", "flipkart", "myntra", "ajio", "meesho", "nykaa", "zudio", "clothes",
            "shirt", "shoe", "shoes", "bag", "shopping", "mall", "electronics", "charger",
            "cable", "headphone", "gift", "pharmacy", "medical", "apollo", "medicine",
            "medplus", "doctor", "clinic", "hospital", "movie", "cinema", "pvr", "inox",
            "bookmyshow", "decor", "furniture", "ikea"
        )
    )

    fun emojiForCategory(category: String): String = when (category) {
        "Groceries" -> "🛒"
        "Rent & Utilities" -> "🏠"
        "Dining & Chai" -> "☕"
        "Travel & Auto" -> "🚗"
        "Bills & Wi-Fi" -> "📶"
        "Shopping" -> "🛍️"
        else -> "🏷️"
    }

    /**
     * Suggests a category from [title] (and optional [notes]) plus group history.
     * Returns null when there is no confident match so the caller keeps the current selection.
     */
    fun suggest(
        title: String,
        notes: String = "",
        historyCategoryByTitle: Map<String, String> = emptyMap()
    ): SmartCategorySuggestion? {
        val cleanTitle = title.trim().lowercase()
        if (cleanTitle.length < 2) return null

        // 1. Learned group history (exact match first, then contains match for longer terms)
        historyCategoryByTitle[cleanTitle]?.takeIf { it in EXPENSE_CATEGORIES }?.let { cat ->
            return SmartCategorySuggestion(category = cat, confidence = "HISTORY", matchedTerm = cleanTitle)
        }
        val historyPartial = historyCategoryByTitle.entries.firstOrNull { (pastTitle, pastCat) ->
            pastCat in EXPENSE_CATEGORIES &&
                pastTitle.length >= 3 &&
                (cleanTitle.contains(pastTitle) || (cleanTitle.length >= 4 && pastTitle.contains(cleanTitle)))
        }
        if (historyPartial != null) {
            return SmartCategorySuggestion(
                category = historyPartial.value,
                confidence = "HISTORY",
                matchedTerm = historyPartial.key
            )
        }

        // 2. Keyword match (word-boundary preferred for short tokens like "vi", "eb", "pg")
        val haystack = "$cleanTitle ${notes.trim().lowercase()}"
        val tokens = haystack.split(Regex("[^a-z0-9]+")).filter { it.isNotEmpty() }.toSet()

        for ((category, keywords) in CATEGORY_KEYWORDS) {
            for (kw in keywords) {
                val matched = if (kw.length <= 3 && !kw.contains(' ')) {
                    kw in tokens
                } else {
                    kw in haystack
                }
                if (matched) {
                    return SmartCategorySuggestion(
                        category = category,
                        confidence = "KEYWORD",
                        matchedTerm = kw
                    )
                }
            }
        }
        return null
    }
}
