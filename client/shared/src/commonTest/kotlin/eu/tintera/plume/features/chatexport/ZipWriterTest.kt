package eu.tintera.plume.features.chatexport

import kotlinx.datetime.LocalDateTime
import okio.Buffer
import okio.FileSystem
import okio.Inflater
import okio.InflaterSource
import okio.Path
import okio.buffer
import okio.use
import kotlin.random.Random
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals

class ZipWriterTest {

    private val fs = FileSystem.SYSTEM
    private val dir: Path = FileSystem.SYSTEM_TEMPORARY_DIRECTORY / "plume-zip-test-${Random.nextLong().toULong()}"

    @AfterTest
    fun cleanUp() = fs.deleteRecursively(dir)

    @Test
    fun crcMatchesReference() {
        // Kontrolní hodnota CRC-32 pro „123456789".
        assertEquals(0xCBF43926.toInt(), Crc32().update("123456789".encodeToByteArray()).value)
        assertEquals(0, Crc32().value)
    }

    @Test
    fun archiveReadsBack() {
        fs.createDirectories(dir / "photos")
        val text = "Žluťoučký kůň <html> ".repeat(500)
        fs.write(dir / "chat.html") { writeUtf8(text) }
        val photo = Random(1).nextBytes(10_000)
        fs.write(dir / "photos" / "p.jpg") { write(photo) }

        val archive = dir / "out.zip"
        ZipWriter(fs, archive, LocalDateTime(2026, 11, 29, 14, 5, 30)).use { zip ->
            zip.add("chat.html", dir / "chat.html", compress = true)
            zip.add("photos/p.jpg", dir / "photos" / "p.jpg", compress = false)
        }

        val entries = readZip(fs.read(archive) { readByteArray() })
        assertEquals(listOf("chat.html", "photos/p.jpg"), entries.map { it.first })
        assertEquals(text, entries[0].second.decodeToString())
        assertEquals(photo.toList(), entries[1].second.toList())
    }

    /**
     * Rozbalí archiv podle centrálního adresáře, jak to dělají běžné nástroje, a ověří CRC i velikosti
     * v lokálních hlavičkách.
     */
    private fun readZip(bytes: ByteArray): List<Pair<String, ByteArray>> {
        fun u16(at: Int) = (bytes[at].toInt() and 0xFF) or ((bytes[at + 1].toInt() and 0xFF) shl 8)
        fun u32(at: Int) = u16(at) or (u16(at + 2) shl 16)
        val end = bytes.size - 22
        assertEquals(0x06054b50, u32(end))
        val count = u16(end + 10)
        var at = u32(end + 16)
        return List(count) {
            assertEquals(0x02014b50, u32(at))
            val method = u16(at + 10)
            val crc = u32(at + 16)
            val compressed = u32(at + 20)
            val size = u32(at + 24)
            val nameLength = u16(at + 28)
            val local = u32(at + 42)
            val name = bytes.decodeToString(at + 46, at + 46 + nameLength)
            at += 46 + nameLength + u16(at + 30) + u16(at + 32)

            assertEquals(0x04034b50, u32(local))
            assertEquals(crc, u32(local + 14), "CRC v lokální hlavičce")
            val dataStart = local + 30 + u16(local + 26) + u16(local + 28)
            val raw = bytes.copyOfRange(dataStart, dataStart + compressed)
            val data = if (method == 8) {
                InflaterSource(Buffer().write(raw), Inflater(true)).buffer().use { it.readByteArray() }
            } else {
                raw
            }
            assertEquals(size, data.size)
            assertEquals(crc, Crc32().update(data).value)
            name to data
        }
    }
}
