package eu.tintera.plume.core.telegram

/**
 * Boosty skupiny nebo kanálu: úroveň a kolik boostů chybí do další (odemyká barvy, vlastní
 * emoji, příběhy…). [premiumMembers] a [premiumPercentage] dostane jen správce, jinak nula.
 */
data class BoostStatus(
    val level: Int,
    val boostCount: Int,
    /** Kolik boostů bylo potřeba na současnou úroveň. */
    val currentLevelBoosts: Int,
    /** Kolik boostů je potřeba na další úroveň; 0 = další úroveň není. */
    val nextLevelBoosts: Int,
    val premiumMembers: Int,
    val premiumPercentage: Double,
    /** Odkaz, přes který členové chat boostnou (`t.me/boost/…`). */
    val boostUrl: String,
) {
    /** Kolik z cesty k další úrovni je hotovo (0..1); u nejvyšší úrovně 1. */
    val progress: Float
        get() {
            val span = nextLevelBoosts - currentLevelBoosts
            if (nextLevelBoosts == 0 || span <= 0) return 1f
            return ((boostCount - currentLevelBoosts).toFloat() / span).coerceIn(0f, 1f)
        }

    /** Kolik boostů chybí do další úrovně; 0 u nejvyšší. */
    val missingBoosts: Int get() = if (nextLevelBoosts == 0) 0 else (nextLevelBoosts - boostCount).coerceAtLeast(0)
}

/**
 * Jeden boost chatu. [booster] je člověk, od kterého boost je; `null` u soutěže bez výherce
 * nebo u smazaného účtu. [count] stejných boostů od téhož (Premium dává víc slotů).
 */
data class ChatBoostEntry(
    val id: String,
    val booster: SenderInfo?,
    val count: Int,
    val source: BoostSource,
    /** Kdy boost vyprší (Unix čas). */
    val expiresAt: Int,
)

/** Odkud boost je: předplatné Premium, dárkový kód od chatu, nebo výhra v jeho soutěži. */
enum class BoostSource { Premium, GiftCode, Giveaway }

/** Stránka boostů; [nextOffset] `null` = dál nic není. */
data class ChatBoostsPage(val boosts: List<ChatBoostEntry>, val nextOffset: String?)
