package eu.tintera.plume.features.conversation

import androidx.compose.animation.core.spring
import androidx.compose.animation.core.SpringSpec
import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.foundation.layout.height
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dev.chrisbanes.haze.blur.HazeBlurStyle
import eu.tintera.plume.core.ui.LocalBackgroundBlurAllowed
import dev.chrisbanes.haze.blur.HazeColorEffect

/** Kam a jak velká se zpráva v nabídce nakreslí. [visibleHeight] je už po zmenšení. */
internal data class MenuMessagePlacement(val top: Dp, val scale: Float, val visibleHeight: Dp) {
    /** Zmenšená zpráva se nevešla ani tak a je dole oříznutá. */
    fun isCropped(anchorHeight: Dp): Boolean = anchorHeight * scale > visibleHeight + 0.5.dp
}

/**
 * Kam se zpráva při otevřené nabídce posune a jak se zmenší. Nad ní pruh reakcí, **pod ní vždycky
 * nabídka** — jako v Google Zprávách.
 *
 * 1. Zpráva, která se s pruhem i nabídkou vejde, se jen dosune do pohledu (a nehne se, když už
 *    v něm je).
 * 2. Vyšší se **zmenší**, ale nejvýš na [MIN_MESSAGE_SCALE] — menší text už nejde přečíst.
 * 3. Když se nevejde ani zmenšená, **ořízne se** a ukáže se její začátek: podle něj uživatel
 *    pozná, o kterou zprávu jde. Celý obsah v nabídce nepotřebuje, ten má v seznamu.
 *
 * Kladný rozdíl `top - anchorTop` posouvá dolů.
 */
internal fun placeMenuMessage(
    anchorTop: Dp,
    anchorHeight: Dp,
    screenHeight: Dp,
    /** Spodek hlavičky chatu plus mezera. */
    topMargin: Dp,
    /** Vstupní pole (nebo navigační lišta) plus mezera. */
    bottomMargin: Dp,
    /** Místo nad zprávou na pruh reakcí i s mezerou; nula, když pruh není. */
    quickRowSpace: Dp,
    /** Místo pod zprávou na nabídku i s mezerou. */
    menuSpace: Dp,
    /**
     * Kolik ze zprávy musí zůstat vidět i v těsném okně (malý telefon, na šířku). Nabídka pak
     * dostane strop výšky a posouvá se — zmizet nesmí zpráva, na kterou se nabídka ptá.
     */
    minVisible: Dp = MIN_MESSAGE_VISIBLE,
): MenuMessagePlacement {
    val minTop = topMargin + quickRowSpace
    val floor = minOf(anchorHeight, minVisible)
    val available = (screenHeight - bottomMargin - menuSpace - minTop).coerceAtLeast(floor)
    if (anchorHeight <= available) {
        return MenuMessagePlacement(
            top = anchorTop.coerceIn(minTop, minTop + available - anchorHeight),
            scale = 1f,
            visibleHeight = anchorHeight,
        )
    }
    val scale = (available / anchorHeight).coerceAtLeast(MIN_MESSAGE_SCALE)
    return MenuMessagePlacement(
        top = minTop,
        scale = scale,
        visibleHeight = minOf(anchorHeight * scale, available),
    )
}

/** Svislé umístění obou kusů. */
internal data class MenuLayout(val quickY: Dp, val menuY: Dp)

/**
 * Kam přijde pruh reakcí a kam nabídka.
 *
 * Výchozí stav je **reakce nad zprávou, nabídka pod ní** — mezi nimi zůstane zpráva vidět.
 * Když se to nevejde, oba kusy se přesunou na tu stranu, kde je místo. Výšky se nepočítají
 * z měření, ale z konstant: obojí si kreslíme sami, takže je známe předem a ušetří se tím
 * snímek, ve kterém by nabídka poskočila na správné místo.
 */
internal fun placeMenu(
    anchorTop: Dp,
    anchorBottom: Dp,
    quickRowHeight: Dp,
    menuHeight: Dp,
    screenHeight: Dp,
    /** Kam nahoře nesmí — stavová lišta plus odstup od kraje. */
    topMargin: Dp,
    /** Totéž dole, kvůli navigační liště. */
    bottomMargin: Dp,
): MenuLayout {
    val gap = MENU_GAP
    var quickY = anchorTop - gap - quickRowHeight
    var menuY = anchorBottom + gap

    // Nevejde se nad zprávu: oba kusy jdou pod ni. Jen když pruh reakcí vůbec je — bez něj
    // (chat bez reakcí) tahle větev nabídku posunula o mezeru níž, nabídka se pod vysokou zprávu
    // přestala vejít, odskočila nad ni a ořízla se k horní mezi, tedy PŘES zprávu.
    if (quickRowHeight > 0.dp && quickY < topMargin) {
        quickY = anchorBottom + gap
        menuY = quickY + quickRowHeight + gap
    }

    // Nevejde se pod zprávu: nabídka jde nad ni, reakce ještě nad nabídku.
    if (menuY + menuHeight > screenHeight - bottomMargin) {
        menuY = anchorTop - gap - menuHeight
        if (quickY + quickRowHeight > menuY) {
            quickY = menuY - gap - quickRowHeight
        }
    }

    fun Dp.clampTo(height: Dp): Dp =
        coerceIn(topMargin, (screenHeight - bottomMargin - height).coerceAtLeast(topMargin))

    return MenuLayout(
        quickY = quickY.clampTo(quickRowHeight),
        menuY = menuY.clampTo(menuHeight),
    )
}

/** Výška vyjetého výběru reakcí a kam se nad něj uklidí pruh rychlých reakcí. */
internal data class ReactionSheetLayout(val height: Dp, val quickY: Dp)

/**
 * Jak vysoký bude vyjetý výběr reakcí a kam se nad něj posune pruh rychlých reakcí.
 *
 * Sheet sedí u spodní hrany a bere podíl výšky okna — ne tolik, aby z výběru byla samostatná
 * obrazovka, a ne tak málo, aby v mřížce byl jeden řádek. Mřížka se posouvá, takže nižší sheet
 * nic neschová, jen se v něm listuje dřív.
 *
 * Pruh reakcí zůstává u zprávy, dokud se nad sheet vejde; jinak se posadí těsně nad něj. Musí
 * zůstat vidět — je to jediné místo, kde je poznat, čeho se výběr týká a co je už použité.
 */
internal fun reactionSheetLayout(
    anchorTop: Dp,
    screenHeight: Dp,
    /** Kam nahoře nesmí — stavová lišta plus odstup od kraje. */
    topMargin: Dp,
): ReactionSheetLayout {
    val height = (screenHeight * REACTION_SHEET_FRACTION)
        .coerceIn(REACTION_SHEET_MIN_HEIGHT, REACTION_SHEET_MAX_HEIGHT)
        // Na nízkém okně se ustoupí, aby nad sheetem zbylo aspoň na pruh reakcí.
        .coerceAtMost((screenHeight - topMargin - MENU_GAP - QUICK_ROW_HEIGHT).coerceAtLeast(0.dp))

    val sheetTop = screenHeight - height
    val highest = (sheetTop - MENU_GAP - QUICK_ROW_HEIGHT).coerceAtLeast(topMargin)

    return ReactionSheetLayout(
        height = height,
        quickY = (anchorTop - MENU_GAP - QUICK_ROW_HEIGHT).coerceIn(topMargin, highest),
    )
}

/** Vodorovné umístění nabídky: k té hraně bubliny, u které zpráva stojí. */
internal fun menuX(anchorLeft: Dp, anchorRight: Dp, isOutgoing: Boolean, screenWidth: Dp): Dp {
    val raw = if (isOutgoing) anchorRight - MENU_WIDTH else anchorLeft
    return raw.coerceIn(
        SCREEN_MARGIN,
        (screenWidth - SCREEN_MARGIN - MENU_WIDTH).coerceAtLeast(SCREEN_MARGIN),
    )
}

/**
 * Závoj: konverzace pod nabídkou se rozostří a lehce ztmavne. Ztmavení je slabší než dřív, kdy
 * bylo to jediné, co zprávu od pozadí oddělovalo — rozostření odsouvá do pozadí samo.
 */
@Composable
internal fun scrimStyle(): HazeBlurStyle {
    val scrim = MaterialTheme.colorScheme.scrim
    val blur = LocalBackgroundBlurAllowed.current
    return remember(scrim, blur) {
        HazeBlurStyle {
            // Systém rozostření nechce („Omezit efekty rozmazání") — kreslí se náhradní závoj.
            // Jen vypnout: zapnuté rozostření rozhoduje Haze sám (pod Androidem 12 ho nemá).
            if (!blur) blurEnabled(false)
            colorEffects(listOf(HazeColorEffect.tint(scrim.copy(alpha = SCRIM_TINT_ALPHA))))
            blurRadius(SCRIM_BLUR_RADIUS)
            noiseFactor(0f)
            // Kde rozostření není (Android 11 a starší), zůstává dřívější závoj.
            fallbackColorEffect(HazeColorEffect.tint(scrim.copy(alpha = SCRIM_FALLBACK_ALPHA)))
        }
    }
}

private val SCRIM_BLUR_RADIUS = 12.dp
private const val SCRIM_TINT_ALPHA = 0.2f
private const val SCRIM_FALLBACK_ALPHA = 0.45f

internal val MENU_GAP = 8.dp

/**
 * Nejmenší zmenšení vysoké zprávy v nabídce. Menší text už nejde přečíst — radši se zpráva
 * ořízne a ukáže se jen její začátek.
 */
internal const val MIN_MESSAGE_SCALE = 0.6f

/** Kolik ze zprávy zůstane v nabídce vidět, i když se nic dalšího nevejde. */
internal val MIN_MESSAGE_VISIBLE = 72.dp

/** Nabídka se nezmenší pod tři řádky; pod tím by posouvání nemělo smysl. */
internal val MENU_MIN_HEIGHT = 160.dp

/** Výška vyblednutí dole u oříznuté zprávy. */
internal val TALL_MESSAGE_FADE = 48.dp

/**
 * Práh dosednutí letu zprávy do nabídky a zpět (průběh 0–1), pod pixel i u dlouhé cesty.
 *
 * Musí být ve SPECU, ne v `Animatable`: spring z motion scheme nese výchozí práh 0,01 a ten
 * práh `Animatable` přebije. Let pak skončil 1 % cesty před cílem (6–10 px u cesty přes
 * ~900 px) a kopie skočila na místo zprávy v seznamu.
 */
internal const val LIFT_THRESHOLD = 0.0005f

/** Tatáž pružina s prahem [LIFT_THRESHOLD]; jiný spec nechá být. */
internal fun FiniteAnimationSpec<Float>.landingPrecisely(): FiniteAnimationSpec<Float> =
    (this as? SpringSpec<Float>)?.let { spring(it.dampingRatio, it.stiffness, LIFT_THRESHOLD) } ?: this

internal val SCREEN_MARGIN = 12.dp
internal val QUICK_ROW_HEIGHT = 52.dp
internal val QUICK_EMOJI_SIZE = 40.dp

/** Rozbalený výběr: podíl výšky okna, podlaha a strop. */
private const val REACTION_SHEET_FRACTION = 0.45f
internal val REACTION_SHEET_MIN_HEIGHT = 220.dp
internal val REACTION_SHEET_MAX_HEIGHT = 400.dp
internal val REACTION_SHEET_PADDING = 8.dp

/** Výška úchytu standardního sheetu (`BottomSheetDefaults.DragHandle`: 4 dp a 22 dp nad i pod). */
internal val SHEET_HANDLE_HEIGHT = 48.dp
