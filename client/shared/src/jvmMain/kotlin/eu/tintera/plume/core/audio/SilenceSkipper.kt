package eu.tintera.plume.core.audio

import kotlin.math.abs

/**
 * Přeskakování ticha na desktopu: z PCM přehrávače (16 bitů, little endian, [channels] kanálů)
 * vyhodí střed každé pauzy delší než [minSilenceFrames] a z ní nechá [paddingFrames] na začátku
 * i na konci — stejně jako `SilenceSkippingAudioProcessor` v Media3, kterým to dělá Android
 * (150 ms, 20 ms, práh 1024). Hlas se nezrychlí ani nezkreslí, jen se zkrátí pauzy.
 *
 * - **Ticho je vzorek pod [threshold] ve všech kanálech.** Rozhoduje se po vzorcích, ne po
 *   oknech: řeč prochází nulou jen na pár vzorků, takže 150 ms tichých vzorků v kuse je
 *   opravdu pauza.
 * - **Krátkou pauzu nejde poznat hned**: dokud ticho netrvá [minSilenceFrames], drží se stranou
 *   a vrátí se celé, když zvuk pokračuje dřív. Až pak se ví, že se bude krátit.
 * - **Kde se krátilo, vrací [Processed.skips]** — přehrávač o vynechaný čas posune pozici, až
 *   přehrávání dojde na to místo; jinak by posuvník zaostával za nahrávkou.
 *
 * Stav drží mezi kousky ([process]); po posunu nebo vypnutí ho vynuluje [reset].
 */
internal class SilenceSkipper(
    private val channels: Int = 2,
    private val threshold: Int = DEFAULT_THRESHOLD,
    private val minSilenceFrames: Int = FfmpegAudioDecoder.OUTPUT_RATE * MIN_SILENCE_MS / 1000,
    private val paddingFrames: Int = FfmpegAudioDecoder.OUTPUT_RATE * PADDING_MS / 1000,
) {
    init {
        require(paddingFrames * 2 < minSilenceFrames) { "Pauza po zkrácení musí být kratší než ta, která se krátí." }
    }

    /** Vynecháno [droppedFrames] vzorků; místo střihu je [atFrame] vzorků od začátku [Processed.bytes]. */
    data class Skip(val atFrame: Int, val droppedFrames: Int)

    class Processed(val bytes: ByteArray, val skips: List<Skip>)

    private val frameBytes = channels * 2

    /** Vzorků ticha v kuse (i ty už vydané a vyhozené). */
    private var silentRun = 0

    /** Ticho za prvním [paddingFrames], které se drží, dokud se neví, jestli je pauza dlouhá. */
    private val held = ByteBuffer()

    /** U dlouhé pauzy posledních [paddingFrames] ticha (kruhově), které se vydají, až zazní zvuk. */
    private val tail = ByteArray(paddingFrames * frameBytes)
    private var tailStart = 0
    private var tailFrames = 0
    private var dropped = 0

    fun process(chunk: ByteArray): Processed {
        val out = ByteBuffer(chunk.size)
        val skips = mutableListOf<Skip>()
        var offset = 0
        while (offset + frameBytes <= chunk.size) {
            if (isSilent(chunk, offset)) {
                silentRun++
                when {
                    silentRun <= paddingFrames -> out.write(chunk, offset, frameBytes)
                    silentRun < minSilenceFrames -> held.write(chunk, offset, frameBytes)
                    else -> {
                        // Pauza je dlouhá: z drženého ticha zůstane jen konec, zbytek se vyhodí.
                        if (held.size > 0) {
                            val heldFrames = held.size / frameBytes
                            val keep = minOf(heldFrames, paddingFrames)
                            for (frame in heldFrames - keep until heldFrames) pushTail(held.array, frame * frameBytes)
                            dropped += heldFrames - keep
                            held.clear()
                        }
                        if (tailFrames == paddingFrames) dropped++
                        pushTail(chunk, offset)
                    }
                }
            } else {
                endSilence(out, skips)
                out.write(chunk, offset, frameBytes)
            }
            offset += frameBytes
        }
        return Processed(out.toByteArray(), skips)
    }

    /** Konec nahrávky: vydá, co se ještě drží (krátká pauza celá, dlouhá zkrácená). */
    fun finish(): Processed {
        val out = ByteBuffer()
        val skips = mutableListOf<Skip>()
        endSilence(out, skips)
        return Processed(out.toByteArray(), skips)
    }

    fun reset() {
        silentRun = 0
        held.clear()
        tailStart = 0
        tailFrames = 0
        dropped = 0
    }

    private fun endSilence(out: ByteBuffer, skips: MutableList<Skip>) {
        if (silentRun == 0) return
        if (held.size > 0) out.write(held.array, 0, held.size)
        if (dropped > 0) skips += Skip(atFrame = out.size / frameBytes, droppedFrames = dropped)
        for (i in 0 until tailFrames) {
            out.write(tail, ((tailStart + i) % paddingFrames) * frameBytes, frameBytes)
        }
        reset()
    }

    private fun pushTail(source: ByteArray, offset: Int) {
        val slot = if (tailFrames < paddingFrames) {
            (tailStart + tailFrames++) % paddingFrames
        } else {
            tailStart.also { tailStart = (tailStart + 1) % paddingFrames }
        }
        source.copyInto(tail, slot * frameBytes, offset, offset + frameBytes)
    }

    private fun isSilent(bytes: ByteArray, offset: Int): Boolean {
        for (channel in 0 until channels) {
            val at = offset + channel * 2
            val sample = (bytes[at].toInt() and 0xFF) or (bytes[at + 1].toInt() shl 8)
            if (abs(sample.toShort().toInt()) >= threshold) return false
        }
        return true
    }

    /** Rostoucí pole bajtů bez kopie při čtení (`array` + `size`). */
    private class ByteBuffer(initial: Int = 1024) {
        var array = ByteArray(maxOf(initial, 16))
        var size = 0

        fun write(source: ByteArray, offset: Int, length: Int) {
            if (size + length > array.size) array = array.copyOf(maxOf(array.size * 2, size + length))
            source.copyInto(array, size, offset, offset + length)
            size += length
        }

        fun clear() {
            size = 0
        }

        fun toByteArray(): ByteArray = array.copyOf(size)
    }

    companion object {
        /** Media3: `DEFAULT_SILENCE_THRESHOLD_LEVEL` (16 bitů), tedy zhruba −30 dBFS. */
        const val DEFAULT_THRESHOLD = 1024
        const val MIN_SILENCE_MS = 150
        const val PADDING_MS = 20
    }
}
