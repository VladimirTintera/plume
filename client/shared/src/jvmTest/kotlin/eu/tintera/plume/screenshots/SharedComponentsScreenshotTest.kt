package eu.tintera.plume.screenshots

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import eu.tintera.plume.core.ui.tabularNumbers
import eu.tintera.plume.ui.components.CardJoin
import eu.tintera.plume.ui.components.ChatAvatar
import eu.tintera.plume.ui.components.DeliveryIcon
import eu.tintera.plume.ui.components.ReactionChip
import eu.tintera.plume.ui.components.SameWidthStack
import eu.tintera.plume.ui.components.SectionedCard
import eu.tintera.plume.ui.components.Waveform
import eu.tintera.plume.ui.model.Delivery
import kotlin.test.Test

/**
 * Pilot snímkových testů ([assertScreenshot]): sdílené komponenty z `:client:ui-components`, jak je
 * kreslí telefon (téma a písmo aplikace). Televize a hodinky je kreslí s jinými rozměry a písmem;
 * ty by hlídal až Robolectric (`docs/roadmap.md`).
 *
 * **Bez emoji a fotek**: emoji bere Skia ze systémového písma (na každém stroji jiné), proto je
 * v čipu barevné kolečko místo kresby; fotky by potřebovaly `FileImageLoader`.
 */
class SharedComponentsScreenshotTest {

    @Test
    fun reactionChips() = assertScreenshot("reaction-chips") {
        BothThemes {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Chip(count = 1, chosen = false)
                Chip(count = 2, chosen = false)
                Chip(count = 2, chosen = true)
                // Zkrácený zápis velkého počtu (televize, hodinky) — odznak nesmí přerůst čip.
                Chip(count = 4_700, chosen = false, countText = "4.7K")
            }
        }
    }

    @Test
    fun deliveryIcons() = assertScreenshot("delivery-icons") {
        BothThemes {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                for (delivery in Delivery.entries) {
                    DeliveryIcon(
                        delivery = delivery,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        failedTint = MaterialTheme.colorScheme.error,
                    )
                }
            }
        }
    }

    @Test
    fun avatarsWithoutPhoto() = assertScreenshot("avatars") {
        BothThemes {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                // Tón avataru se bere z id chatu; čtyři id dají všechny čtyři dvojice barev.
                ChatAvatar(chatId = 1, title = "Jana Nováková", photoFileId = null, size = 48.dp)
                ChatAvatar(chatId = 2, title = "Plume", photoFileId = null, size = 48.dp, shape = RoundedCornerShape(12.dp))
                ChatAvatar(chatId = 3, title = "Šimon", photoFileId = null, size = 32.dp)
                ChatAvatar(chatId = 4, title = "", photoFileId = null, size = 32.dp)
                ChatAvatar(chatId = 5, title = "Saved", photoFileId = null, size = 48.dp, savedMessages = true)
            }
        }
    }

    /**
     * Anatomie karty zprávy: hlavička a tělo přesně v šířce média (kotvy), ať je zpráva jedna
     * karta, ne fotka v rámečku (`MessageCardParts` v `ui-model`).
     */
    @Test
    fun sameWidthCard() = assertScreenshot("same-width-card") {
        BothThemes {
            val colors = MaterialTheme.colorScheme
            SameWidthStack(
                modifier = Modifier.clip(RoundedCornerShape(20.dp)).background(colors.surfaceContainerHigh),
                above = {
                    Text(
                        "Forwarded from Jana",
                        style = MaterialTheme.typography.labelMedium,
                        color = colors.primary,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                    )
                },
                anchor = { Box(Modifier.size(width = 180.dp, height = 100.dp).background(colors.tertiaryContainer)) },
                below = {
                    Text(
                        // Popisek delší než médium se zalomí v jeho šířce, kartu nerozšíří.
                        "A caption that is longer than the photo is wide wraps inside the card",
                        style = MaterialTheme.typography.bodyMedium,
                        color = colors.onSurface,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                    )
                },
            )
        }
    }

    /**
     * Karta z dílů ([SectionedCard]) v obou stylech spoje vedle sebe: bez spáry (výchozí) a se
     * spárou. Citace je užší než fotka pod ní — její plocha se kreslí přes celou šířku karty; díl
     * bez plochy (`Color.Transparent`) zastupuje fotku, odpověď pod ní se roztáhne na její šířku.
     */
    @Test
    fun sectionedCard() = assertScreenshot("sectioned-card") {
        BothThemes {
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                for (join in listOf(CardJoin.Seamless, CardJoin.Seam())) {
                    val colors = MaterialTheme.colorScheme
                    SectionedCard(shape = RoundedCornerShape(20.dp), color = colors.surfaceContainerHigh, join = join) {
                        section(colors.tertiaryContainer) {
                            Text(
                                "Jana: quoted line",
                                style = MaterialTheme.typography.labelMedium,
                                color = colors.onTertiaryContainer,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                            )
                        }
                        section(Color.Transparent) { Box(Modifier.size(width = 220.dp, height = 60.dp).background(colors.primary)) }
                        section {
                            Text(
                                "Reply under the photo",
                                style = MaterialTheme.typography.bodyMedium,
                                color = colors.onSurface,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                            )
                        }
                    }
                }
            }
        }
    }

    /**
     * Karta s kotvou ([SectionedCard], `section(anchor = true)`): šířku dává snímek, hlavička
     * i popisek delší než snímek se zalomí do jeho šířky — v obou stylech spoje.
     */
    @Test
    fun sectionedCardAnchor() = assertScreenshot("sectioned-card-anchor") {
        BothThemes {
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                for (join in listOf(CardJoin.Seamless, CardJoin.Seam())) {
                    val colors = MaterialTheme.colorScheme
                    SectionedCard(shape = RoundedCornerShape(20.dp), color = colors.surfaceContainerHigh, join = join) {
                        section {
                            Text(
                                "Forwarded from Jana",
                                style = MaterialTheme.typography.labelMedium,
                                color = colors.primary,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                            )
                        }
                        section(Color.Transparent, anchor = true) { Box(Modifier.size(width = 180.dp, height = 100.dp).background(colors.tertiaryContainer)) }
                        section {
                            Text(
                                "A caption that is longer than the photo is wide wraps inside the card",
                                style = MaterialTheme.typography.bodyMedium,
                                color = colors.onSurface,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                            )
                        }
                    }
                }
            }
        }
    }

    @Test
    fun waveform() = assertScreenshot("waveform") {
        BothThemes {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                for (progress in listOf(0f, 0.4f, 1f)) {
                    Waveform(
                        bars = WAVEFORM,
                        progress = progress,
                        played = MaterialTheme.colorScheme.primary,
                        unplayed = MaterialTheme.colorScheme.outlineVariant,
                        modifier = Modifier.size(width = 160.dp, height = 24.dp),
                    )
                }
            }
        }
    }

    @Composable
    private fun Chip(count: Int, chosen: Boolean, countText: String = count.toString()) {
        ReactionChip(
            count = count,
            chosen = chosen,
            onClick = null,
            countStyle = MaterialTheme.typography.labelSmall.tabularNumbers(),
            countText = countText,
        ) {
            // Místo emoji (systémové písmo, na každém stroji jiné) barevné kolečko.
            Box(Modifier.size(14.dp).clip(CircleShape).background(Color(0xFFFFC83D)))
        }
    }

    private companion object {
        /** Pevné vzorky vlny (0–1), ať snímek nezávisí na náhodě. */
        val WAVEFORM = List(32) { i -> listOf(0.2f, 0.5f, 0.9f, 0.6f, 0.3f, 0.75f, 1f, 0.4f)[i % 8] }
    }
}
