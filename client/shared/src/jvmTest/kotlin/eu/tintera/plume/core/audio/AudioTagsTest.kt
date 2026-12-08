package eu.tintera.plume.core.audio

import eu.tintera.plume.core.telegram.OutgoingAttachment
import eu.tintera.plume.core.ui.prepareAttachment
import java.awt.image.BufferedImage
import java.io.ByteArrayOutputStream
import java.io.File
import javax.imageio.ImageIO
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertNull

/**
 * Skladba na desktopu ze značek souboru přes FFmpeg. Značky ID3v2.3 (název s diakritikou
 * v UTF-16, interpret, obal JPEG 400 × 200) se skládají v testu před dvousekundovou MP3
 * z `audio/music.mp3`, ať je vidět, co přesně soubor nese.
 */
class AudioTagsTest {

    @Test
    fun skladbaSeZnackamiMaNazevInterpretaDelkuIObal() {
        val audio = assertNotNull(readAudioTags(taggedMp3()))
        assertEquals("Píseň o Plume", audio.title)
        assertEquals("Plume", audio.performer)
        assertEquals(2, audio.durationSeconds)
        val cover = assertNotNull(audio.cover)
        // Delší strana na 320 px, poměr zůstává.
        assertEquals(320, cover.width)
        assertEquals(160, cover.height)
        assertNotNull(ImageIO.read(File(cover.path)), "obal je čitelný JPEG")
    }

    @Test
    fun skladbaBezZnacekJeSkladbaBezNazvu() {
        val audio = assertNotNull(readAudioTags(fixture("music.mp3")))
        assertNull(audio.title)
        assertNull(audio.cover)
        assertEquals(2, audio.durationSeconds)
    }

    @Test
    fun vyberSouboruPosleHudbuJakoSkladbu() {
        assertIs<OutgoingAttachment.Audio>(prepareAttachment(taggedMp3(), media = false))
    }

    @Test
    fun souborSPriponouMp3KteryZvukNeniOdejdeJakoSoubor() {
        val fake = File.createTempFile("not-music", ".mp3").apply { writeText("tohle není MP3") }
        assertIs<OutgoingAttachment.Document>(prepareAttachment(fake, media = false))
    }

    private fun fixture(name: String): File {
        val file = File.createTempFile("audio", ".$name")
        file.writeBytes(checkNotNull(javaClass.getResourceAsStream("/audio/$name")).readBytes())
        return file
    }

    private fun taggedMp3(): File {
        val mp3 = withoutId3(checkNotNull(javaClass.getResourceAsStream("/audio/music.mp3")).readBytes())
        val cover = ByteArrayOutputStream().also {
            ImageIO.write(BufferedImage(400, 200, BufferedImage.TYPE_INT_RGB), "jpeg", it)
        }.toByteArray()
        val frames = textFrame("TIT2", "Píseň o Plume") + textFrame("TPE1", "Plume") +
            frame("APIC", byteArrayOf(0) + "image/jpeg".toByteArray() + byteArrayOf(0, 3, 0) + cover)
        val header = "ID3".toByteArray() + byteArrayOf(3, 0, 0) + syncsafe(frames.size)
        return File.createTempFile("tagged", ".mp3").apply { writeBytes(header + frames + mp3) }
    }

    /** Textový rámec v UTF-16 s BOM (kódování 1) — jen tak ID3v2.3 unese diakritiku. */
    private fun textFrame(id: String, text: String): ByteArray =
        frame(id, byteArrayOf(1) + text.toByteArray(Charsets.UTF_16))

    private fun frame(id: String, body: ByteArray): ByteArray {
        val size = body.size
        val sizeBytes = byteArrayOf((size ushr 24).toByte(), (size ushr 16).toByte(), (size ushr 8).toByte(), size.toByte())
        return id.toByteArray() + sizeBytes + byteArrayOf(0, 0) + body
    }

    private fun syncsafe(size: Int): ByteArray =
        byteArrayOf((size shr 21 and 0x7F).toByte(), (size shr 14 and 0x7F).toByte(), (size shr 7 and 0x7F).toByte(), (size and 0x7F).toByte())

    /** Bez případné ID3 hlavičky, kterou do testovací MP3 zapsal FFmpeg — jinak by byly dvě. */
    private fun withoutId3(bytes: ByteArray): ByteArray {
        if (bytes.size < 10 || bytes.decodeToString(0, 3) != "ID3") return bytes
        val size = (0 until 4).fold(0) { acc, i -> (acc shl 7) or (bytes[6 + i].toInt() and 0x7F) }
        return bytes.copyOfRange(10 + size, bytes.size)
    }
}
