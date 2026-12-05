package eu.tintera.plume.core.storage

import android.content.Context
import android.os.StatFs

/**
 * [DownloadSpace] na Androidu: volné místo z `StatFs` nad adresářem aplikace (tam leží soubory
 * TDLib) a uvolnění přes [AutoStorageCleaner.freeUpNow] — stejný zámek jako automatický úklid
 * a ruční vyčištění, souběžné `optimizeStorage` TDLib ruší.
 */
class AndroidDownloadSpace(
    private val context: Context,
    private val cleaner: AutoStorageCleaner,
    override val reserveBytes: Long,
) : DownloadSpace {
    override fun freeBytes(): Long = runCatching { StatFs(context.filesDir.path).availableBytes }.getOrDefault(Long.MAX_VALUE)

    override suspend fun makeRoom(): Long = cleaner.freeUpNow().getOrDefault(0L)
}
