package eu.tintera.plume.features.chatexport

import kotlinx.datetime.LocalDateTime
import okio.Buffer
import okio.BufferedSink
import okio.Closeable
import okio.Deflater
import okio.DeflaterSink
import okio.FileSystem
import okio.IOException
import okio.Path
import okio.buffer
import okio.use

/**
 * Archiv ZIP pro export chatu, v common kódu nad okio (jde i na iOS, kde `java.util.zip` není).
 *
 * - **Každá položka je soubor na disku** a čte se dvakrát: napřed kvůli CRC a velikosti, pak do
 *   archivu. Hlavička tak nese skutečné hodnoty a archiv nepotřebuje datový popisovač za daty —
 *   s ním u nekomprimované položky neumí počítat třeba `ZipInputStream` z Javy.
 * - **Text (HTML, JSON) se komprimuje, fotky ne**: JPEG už komprimovaný je, deflate by jen
 *   pálil procesor. Komprimovaná data jdou napřed do paměti — to je jen zlomek textu.
 * - **Bez ZIP64**: archiv nad 4 GB odmítne výjimkou. Export s fotkami ho běžně nedosáhne.
 * - **Jména v UTF-8** (příznak 11), čas položek je čas exportu v místním čase (DOS formát).
 */
class ZipWriter(
    private val fileSystem: FileSystem,
    target: Path,
    private val time: LocalDateTime,
) : Closeable {
    private val sink: BufferedSink = fileSystem.sink(target).buffer()
    private val entries = mutableListOf<Entry>()
    private var offset = 0L

    private class Entry(val name: ByteArray, val method: Int, val crc: Int, val compressedSize: Long, val size: Long, val offset: Long)

    /** Přidá soubor [source] do archivu pod jménem [name] (s lomítky, bez úvodního `/`). */
    fun add(name: String, source: Path, compress: Boolean) {
        val nameBytes = name.encodeToByteArray()
        var crc = Crc32()
        var size = 0L
        fileSystem.source(source).buffer().use { input ->
            val chunk = ByteArray(CHUNK)
            while (true) {
                val read = input.read(chunk)
                if (read == -1) break
                crc = crc.update(chunk, 0, read)
                size += read
            }
        }
        // Holý deflate bez obálky zlib (`nowrap`), jak ho ZIP chce. Zavření dopíše konec proudu.
        val deflated: Buffer? = if (compress) {
            Buffer().also { out ->
                DeflaterSink(out, Deflater(DEFLATE_LEVEL, true)).buffer().use { deflater ->
                    fileSystem.source(source).use { deflater.writeAll(it) }
                }
            }
        } else {
            null
        }
        val compressedSize = deflated?.size ?: size
        val entry = Entry(nameBytes, if (compress) METHOD_DEFLATE else METHOD_STORE, crc.value, compressedSize, size, offset)
        checkSize(entry.offset)
        checkSize(compressedSize)
        writeLocalHeader(entry)
        if (deflated != null) {
            sink.writeAll(deflated)
        } else {
            fileSystem.source(source).use { sink.writeAll(it) }
        }
        offset += compressedSize
        entries += entry
    }

    override fun close() {
        val directoryStart = offset
        entries.forEach { writeCentralHeader(it) }
        val directorySize = offset - directoryStart
        checkSize(directoryStart)
        sink.writeIntLe(END_SIGNATURE)
        sink.writeShortLe(0) // číslo disku
        sink.writeShortLe(0) // disk s adresářem
        sink.writeShortLe(entries.size)
        sink.writeShortLe(entries.size)
        sink.writeIntLe(directorySize.toInt())
        sink.writeIntLe(directoryStart.toInt())
        sink.writeShortLe(0) // komentář
        sink.close()
    }

    private fun writeLocalHeader(entry: Entry) {
        sink.writeIntLe(LOCAL_SIGNATURE)
        sink.writeShortLe(VERSION)
        sink.writeShortLe(FLAG_UTF8)
        sink.writeShortLe(entry.method)
        sink.writeShortLe(dosTime())
        sink.writeShortLe(dosDate())
        sink.writeIntLe(entry.crc)
        sink.writeIntLe(entry.compressedSize.toInt())
        sink.writeIntLe(entry.size.toInt())
        sink.writeShortLe(entry.name.size)
        sink.writeShortLe(0) // extra
        sink.write(entry.name)
        offset += LOCAL_HEADER + entry.name.size
    }

    private fun writeCentralHeader(entry: Entry) {
        sink.writeIntLe(CENTRAL_SIGNATURE)
        sink.writeShortLe(VERSION) // vytvořeno verzí
        sink.writeShortLe(VERSION) // potřebná verze
        sink.writeShortLe(FLAG_UTF8)
        sink.writeShortLe(entry.method)
        sink.writeShortLe(dosTime())
        sink.writeShortLe(dosDate())
        sink.writeIntLe(entry.crc)
        sink.writeIntLe(entry.compressedSize.toInt())
        sink.writeIntLe(entry.size.toInt())
        sink.writeShortLe(entry.name.size)
        sink.writeShortLe(0) // extra
        sink.writeShortLe(0) // komentář
        sink.writeShortLe(0) // disk
        sink.writeShortLe(0) // vnitřní atributy
        sink.writeIntLe(0) // vnější atributy
        sink.writeIntLe(entry.offset.toInt())
        sink.write(entry.name)
        offset += CENTRAL_HEADER + entry.name.size
    }

    private fun dosTime(): Int = (time.hour shl 11) or (time.minute shl 5) or (time.second / 2)

    private fun dosDate(): Int = ((time.year - 1980).coerceAtLeast(0) shl 9) or ((time.month.ordinal + 1) shl 5) or time.day

    private fun checkSize(value: Long) {
        if (value > MAX_SIZE) throw IOException("Export is larger than 4 GB")
    }

    private companion object {
        const val LOCAL_SIGNATURE = 0x04034b50
        const val CENTRAL_SIGNATURE = 0x02014b50
        const val END_SIGNATURE = 0x06054b50
        const val VERSION = 20
        const val FLAG_UTF8 = 1 shl 11
        const val METHOD_STORE = 0
        const val METHOD_DEFLATE = 8
        const val LOCAL_HEADER = 30
        const val CENTRAL_HEADER = 46
        const val DEFLATE_LEVEL = 6
        const val CHUNK = 64 * 1024
        const val MAX_SIZE = 0xFFFF_FFFFL
    }
}

/** CRC-32 (IEEE 802.3), jak ho chce ZIP; neměnná hodnota, [update] vrací novou. */
internal class Crc32(private val state: Int = -1) {
    val value: Int get() = state.inv()

    fun update(bytes: ByteArray, offset: Int = 0, length: Int = bytes.size): Crc32 {
        var crc = state
        for (index in offset until offset + length) {
            crc = TABLE[(crc xor bytes[index].toInt()) and 0xFF] xor (crc ushr 8)
        }
        return Crc32(crc)
    }

    private companion object {
        val TABLE = IntArray(256) { n ->
            var c = n
            repeat(8) { c = if (c and 1 != 0) (c ushr 1) xor 0xEDB88320.toInt() else c ushr 1 }
            c
        }
    }
}
