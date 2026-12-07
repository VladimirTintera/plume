package eu.tintera.plume.core.telegram

import co.touchlab.kermit.Logger
import dev.g000sha256.tdl.TdlClient
import dev.g000sha256.tdl.dto.File
import dev.g000sha256.tdl.dto.Location
import dev.g000sha256.tdl.toResult
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import eu.tintera.plume.core.storage.DownloadSpace
import eu.tintera.plume.core.storage.DownloadSpaceGate
import eu.tintera.plume.core.ui.UiText
import kotlin.time.TimeSource
import eu.tintera.plume.resources.Res
import eu.tintera.plume.resources.file_download_failed
import eu.tintera.plume.resources.file_no_space
import eu.tintera.plume.resources.file_unavailable

/**
 * Stahování souborů nad TDLib.
 *
 * Drží mapu `fileId → StateFlow<FileState>`. Jeden stav na soubor znamená, že když tentýž obrázek
 * visí na dvou místech (náhled v seznamu i v konverzaci), sdílí jedno stahování a jeden průběh.
 *
 * S [space] (televize) se stahování pouští přes [DownloadSpaceGate]: nevejde-li se soubor
 * i s rezervou, nezačne, a dojde-li místo během stahování, zastaví se všechna. Soubor pak má
 * stav `Failed` s hláškou o místě, dokud o něj někdo nepožádá znovu (nový odběr, [retryDownload]).
 */
class TdlFileRepository(
    private val holder: TelegramClientHolder,
    private val scope: CoroutineScope,
    space: DownloadSpace? = null,
) : FileRepository {

    private val logger = Logger.withTag("Files")

    private val client: TdlClient get() = holder.client

    private val gate: DownloadSpaceGate? = space?.let { platform ->
        val start = TimeSource.Monotonic.markNow()
        DownloadSpaceGate(platform, nowMs = { start.elapsedNow().inWholeMilliseconds })
    }

    /** Soubory, které se právě stahují — při nedostatku místa se zastaví všechny. */
    private val active = mutableSetOf<Int>()

    /** Soubory zastavené kvůli místu: update „nestahuje se" jim nesmí přepsat hlášku na `Pending`. */
    private val outOfSpace = mutableSetOf<Int>()

    private val states = mutableMapOf<Int, MutableStateFlow<FileState>>()
    private val uploads = mutableMapOf<Int, MutableStateFlow<Float?>>()
    private val mutex = Mutex()

    /**
     * Mapy, o které už se žádalo. `getMapThumbnailFile` je lokální, ale mapa se skládá při každém
     * návratu položky do seznamu; `fileId` je pro tentýž výřez pořád stejné. Čistí se
     * s výměnou klienta — `fileId` platí jen v jedné databázi.
     */
    private val maps = mutableMapOf<MapRequest, Int>()

    /** Soubory, na které už request odešel — aby se stahování nespouštělo znovu při každém odběru. */
    private val requested = mutableSetOf<Int>()

    /** Soubory, jejichž dokončení se právě ověřuje dotazem ([confirmFinished]) — nejvýš jedna kontrola na soubor. */
    private val confirming = mutableSetOf<Int>()

    /**
     * Pořadí zápisů stavu: update proti snímku z `getFile` ([publishSnapshot]). Pod ním i počet
     * updatů každého souboru. Zvlášť od [mutex], protože [publish] si [mutex] bere sám.
     */
    private val publishLock = Mutex()
    private val updateCounts = mutableMapOf<Int, Int>()

    init {
        // Průběh chodí updaty pro VŠECHNY soubory, ne jen ty, o které jsme požádali.
        scope.launch {
            holder.updates { fileUpdates }.collect { update ->
                publishLock.withLock {
                    updateCounts[update.file.id] = (updateCounts[update.file.id] ?: 0) + 1
                    publish(update.file)
                }
            }
        }

        // `fileId` platí jen v rámci jedné databáze TDLib. Po odhlášení dostane nový účet čísla
        // znovu od začátku, takže by stará mapa vydávala cizí soubory pod novými id.
        scope.launch {
            holder.replaced.collect {
                mutex.withLock {
                    states.clear()
                    uploads.clear()
                    requested.clear()
                    confirming.clear()
                    maps.clear()
                    active.clear()
                    outOfSpace.clear()
                }
                publishLock.withLock { updateCounts.clear() }
            }
        }
    }

    /**
     * Flow se staví líně (`flow { }`), aby se k mapě stavů sahalo **jen uvnitř korutiny**, kde
     * se dá vzít zámek. Kdyby se mapa četla přímo v těle funkce, sahalo by se na ni z kompozice
     * (hlavní vlákno) i z odběru `fileUpdates` (Dispatchers.Default) najednou.
     */
    override fun file(fileId: Int): Flow<FileState> = flow {
        // Hláška o místě patřila minulému pokusu. Nový odběr (video puštěné znovu po vyčištění
        // mezipaměti) by ji jinak dostal jako první stav a přehrávač by skončil dřív, než
        // [request] rozhodne znovu; když místo pořád není, [request] ji vrátí.
        if (mutex.withLock { outOfSpace.remove(fileId) }) stateOf(fileId).value = FileState.Pending
        // Stahování se spouští jako vedlejší efekt odběru — UI tak nemusí volat nic navíc
        // a nemůže se stát, že se obrázek nikdy nezačne stahovat, protože to někdo zapomněl.
        scope.launch { request(fileId) }
        emitAll(stateOf(fileId).asStateFlow())
    }

    override fun observe(fileId: Int): Flow<FileState> = flow {
        scope.launch { peek(fileId) }
        emitAll(stateOf(fileId).asStateFlow())
    }

    /**
     * Načte stav souboru z TDLib, nic nestahuje. Jen dokud o souboru nic nevíme — známý stav
     * drží updaty, a o soubor, o který už se žádalo, se stará [request].
     */
    private suspend fun peek(fileId: Int) {
        if (stateOf(fileId).value != FileState.Pending) return
        val seen = updatesOf(fileId)
        client.getFile(fileId)
            .toResult()
            .onSuccess { publishSnapshot(it, seen) }
            .onFailure { failure -> logger.w { "getFile($fileId) bez stahování selhalo: ${failure.message}" } }
    }

    override fun uploadProgress(fileId: Int): Flow<Float?> = flow {
        emitAll(uploadStateOf(fileId).asStateFlow())
    }

    private suspend fun uploadStateOf(fileId: Int): MutableStateFlow<Float?> =
        mutex.withLock { uploads.getOrPut(fileId) { MutableStateFlow(null) } }

    override suspend fun retryDownload(fileId: Int) {
        mutex.withLock {
            requested.remove(fileId)
            outOfSpace.remove(fileId)
        }
        request(fileId)
    }

    override suspend fun cancelDownload(fileId: Int) {
        mutex.withLock { requested.remove(fileId) }
        logger.d { "Ruším stahování souboru $fileId" }
        client.cancelDownloadFile(fileId = fileId, onlyIfPending = false)
            .toResult()
            .onFailure { failure -> logger.w { "cancelDownloadFile($fileId) selhalo: ${failure.message}" } }
    }

    /**
     * Přesune stahování na [offset]. Používá to streamování videa, když si přehrávač řekne
     * o data mimo souvisle stažený úsek — typicky o `moov` atom na konci souboru.
     *
     * Volá se z vlákna přehrávače, takže nic nečeká na výsledek: nový stav dorazí updatem
     * jako u běžného stahování. Opakované volání se stejným offsetem TDLib nevadí.
     */
    override suspend fun downloadFrom(fileId: Int, offset: Long) {
        if (!allowDownload(fileId, remainingBytes = 0)) return
        logger.d { "Stahování souboru $fileId se přesouvá na $offset" }
        client.downloadFile(
            fileId = fileId,
            priority = DEFAULT_PRIORITY,
            offset = offset,
            // 0 = zbytek souboru od offsetu.
            limit = 0,
            synchronous = false,
        )
            .toResult()
            .onFailure { failure -> logger.w { "downloadFile($fileId, offset=$offset) selhalo: ${failure.message}" } }
    }

    override suspend fun mapThumbnail(map: MapRequest): Int? {
        mutex.withLock { maps[map] }?.let { return it }
        return client.getMapThumbnailFile(
            location = Location(latitude = map.latitude, longitude = map.longitude, horizontalAccuracy = 0.0),
            zoom = map.zoom,
            width = map.width,
            height = map.height,
            scale = map.scale,
            chatId = map.chatId,
        )
            .toResult()
            .onFailure { failure -> logger.w { "getMapThumbnailFile($map) selhalo: ${failure.message}" } }
            .getOrNull()
            ?.also { file -> publishSnapshot(file, seenUpdates = 0) }
            ?.id
            ?.also { id -> mutex.withLock { maps[map] = id } }
    }

    private suspend fun request(fileId: Int) {
        val alreadyRequested = mutex.withLock { !requested.add(fileId) }
        if (alreadyRequested) return

        logger.d { "Žádám o soubor $fileId" }
        // Aktuální stav — soubor už může být na disku z dřívějška, pak se nestahuje nic.
        val seen = updatesOf(fileId)
        client.getFile(fileId)
            .toResult()
            .onSuccess { current ->
                logger.d {
                    "getFile($fileId): staženo=${current.local.isDownloadingCompleted} " +
                        "stahuje=${current.local.isDownloadingActive} lzeStáhnout=${current.local.canBeDownloaded} " +
                        "cesta='${current.local.path}' ${current.local.downloadedSize}/${current.expectedSize}"
                }
                publishSnapshot(current, seen)
                if (current.local.isDownloadingCompleted) return@onSuccess

                if (!current.local.canBeDownloaded) {
                    stateOf(fileId).value = FileState.Failed(UiText(Res.string.file_download_failed))
                    return@onSuccess
                }
                val total = current.size.takeIf { it > 0 } ?: current.expectedSize
                if (!allowDownload(fileId, remainingBytes = total - current.local.downloadedSize)) return@onSuccess

                client.downloadFile(
                    fileId = fileId,
                    // 1 = nejvyšší priorita. Řadí fronty, když je ke stažení víc věcí najednou.
                    priority = DEFAULT_PRIORITY,
                    offset = 0,
                    // 0 = celý soubor.
                    limit = 0,
                    // `false` = vrať se hned, průběh přijde updaty. S `true` by volání čekalo
                    // na dokončení celého stahování a UI by mezitím nemělo co ukázat.
                    synchronous = false,
                )
                    .toResult()
                    .onFailure { failure ->
                        logger.w { "downloadFile($fileId) selhalo: ${failure.message}" }
                        stateOf(fileId).value =
                            FileState.Failed(failure.userMessage(Res.string.file_download_failed))
                    }
            }
            .onFailure { failure ->
                logger.w { "getFile($fileId) selhalo: ${failure.message}" }
                stateOf(fileId).value = FileState.Failed(failure.userMessage(Res.string.file_unavailable))
            }
    }

    /**
     * Pustí stahování, jen když se zbytek souboru vejde (bez [gate] vždycky). Když ne, soubor
     * dostane hlášku o místě a zapomene se, že se o něj žádalo — nový odběr to zkusí znovu,
     * třeba po vyčištění mezipaměti.
     */
    private suspend fun allowDownload(fileId: Int, remainingBytes: Long): Boolean {
        val gate = gate ?: return true
        if (gate.allows(remainingBytes)) {
            mutex.withLock { outOfSpace.remove(fileId) }
            return true
        }
        logger.w { "Soubor $fileId se nestáhne: na disku dochází místo (zbývá stáhnout $remainingBytes B)" }
        markOutOfSpace(fileId)
        return false
    }

    private suspend fun markOutOfSpace(fileId: Int) {
        mutex.withLock {
            requested.remove(fileId)
            outOfSpace.add(fileId)
        }
        stateOf(fileId).value = FileState.Failed(UiText(Res.string.file_no_space))
    }

    /** Došlo místo během stahování: zastaví všechna, dokud TDLib má kam zapsat svůj deník. */
    private fun stopAllForSpace() {
        scope.launch {
            val stopping = mutex.withLock { active.toList().also { active.clear() } }
            if (stopping.isEmpty()) return@launch
            logger.w { "Na disku dochází místo: zastavuji stahování $stopping" }
            for (fileId in stopping) {
                markOutOfSpace(fileId)
                client.cancelDownloadFile(fileId = fileId, onlyIfPending = false)
                    .toResult()
                    .onFailure { failure -> logger.w { "cancelDownloadFile($fileId) selhalo: ${failure.message}" } }
            }
        }
    }

    private suspend fun updatesOf(fileId: Int): Int = publishLock.withLock { updateCounts[fileId] ?: 0 }

    /**
     * Stav ze SNÍMKU (`getFile`, [seenUpdates] = počet updatů souboru před dotazem) zapíše, jen
     * když mezitím nedorazil update téhož souboru; vrátí, jestli zapsal. Snímek je z doby
     * dotazu: odpověď „stahuje se, 99 %" doběhla po updatu „hotovo", přepsala ho — a hotový
     * soubor už žádný další update nedostane, takže zůstal napořád rozestahovaný (viz „Akce nad
     * chatem" v `docs/poznatky/seznam-chatu.md`, táž past u seznamu chatů).
     */
    private suspend fun publishSnapshot(file: File, seenUpdates: Int): Boolean = publishLock.withLock {
        if ((updateCounts[file.id] ?: 0) != seenUpdates) return@withLock false
        publish(file)
        true
    }

    private suspend fun publish(file: File) {
        val local = file.local
        val stopped = mutex.withLock {
            if (local.isDownloadingActive && !local.isDownloadingCompleted) active.add(file.id) else active.remove(file.id)
            if (local.isDownloadingCompleted) outOfSpace.remove(file.id)
            file.id in outOfSpace
        }
        if (local.isDownloadingActive && gate?.runningOut() == true) stopAllForSpace()

        val state = when {
            // Cesta je vyplněná i u rozestavěného souboru, takže samotné `path.isNotEmpty()`
            // jako podmínka hotovosti nestačí — musí se ptát na `isDownloadingCompleted`.
            local.isDownloadingCompleted && local.path.isNotEmpty() -> FileState.Ready(local.path)

            local.isDownloadingActive -> {
                val total = file.size.takeIf { it > 0 } ?: file.expectedSize
                val progress = if (total > 0) {
                    (local.downloadedSize.toDouble() / total.toDouble()).toFloat().coerceIn(0f, 1f)
                } else {
                    0f
                }
                FileState.Downloading(
                    progress = progress,
                    // Rozestavěný soubor už na disku je; streamování z něj čte souvislý úsek.
                    path = local.path.takeIf { it.isNotEmpty() },
                    downloadOffset = local.downloadOffset,
                    downloadedPrefixSize = local.downloadedPrefixSize,
                    totalSize = total,
                )
            }

            // Zastavené kvůli místu si hlášku nechá, i když TDLib hlásí „nestahuje se".
            stopped -> FileState.Failed(UiText(Res.string.file_no_space))

            else -> FileState.Pending
        }

        val flow = stateOf(file.id)
        /*
         * Hotový soubor, který přestal být hotový, někdo SMAZAL (úklid úložiště, `optimizeStorage`).
         * Zapomene se, že se o něj žádalo — jinak by `request` u dalšího odběru skončil hned na
         * začátku a obrázek by se už nikdy znovu nestáhl. Kdo ho zrovna kreslí, dostane `Pending`;
         * nový odběr (otevřený chat) ho stáhne.
         */
        if (flow.value is FileState.Ready && state is FileState.Pending) {
            mutex.withLock { requested.remove(file.id) }
            logger.d { "Soubor ${file.id} zmizel z disku, příští odběr ho stáhne znovu" }
        }
        flow.value = state

        val fullSize = file.size.takeIf { it > 0 } ?: file.expectedSize
        if (looksFinished(local.isDownloadingActive, local.isDownloadingCompleted, local.downloadedSize, fullSize)) {
            confirmFinished(file.id)
        }

        // Nahrávání se hlásí stejným updatem. Mapa se plní jen u souborů, které se nahrávají nebo
        // o které si někdo řekl — ne u každého staženého obrázku.
        val remote = file.remote
        val uploading = remote.isUploadingActive && !remote.isUploadingCompleted
        val tracked = mutex.withLock { uploads[file.id] }
        if (uploading || tracked != null) {
            val total = file.size.takeIf { it > 0 } ?: file.expectedSize
            uploadStateOf(file.id).value = if (uploading && total > 0) {
                (remote.uploadedSize.toDouble() / total.toDouble()).toFloat().coerceIn(0f, 1f)
            } else if (uploading) {
                0f
            } else {
                null
            }
        }
    }

    /**
     * Ověří dotazem, že stažený soubor je opravdu hotový — update, který by to řekl, nemusí přijít.
     *
     * TDLib po stažení pozná, že tentýž soubor už má pod jinými id (bot poslal skladbu, která
     * v chatu už byla), a soubory SLOUČÍ. Updaty „hotovo" pak pošle jen pro ta starší id;
     * stahované id dostane jako poslední update ještě „stahuje, 73531 ze 73531" a dál nic.
     * `getFile` o chvíli později přitom hlásí hotovo. Bez téhle kontroly čekal přehrávač
     * skladby na stav, který nikdy nepřišel, a točil se navždy.
     *
     * Ptá se několikrát s rostoucí prodlevou, dokud soubor tak vypadá; dokončení, které dorazí
     * updatem, kontrolu ukončí samo (další dotaz už „vypadá hotově" nesplní).
     */
    private fun confirmFinished(fileId: Int) {
        scope.launch {
            if (!mutex.withLock { confirming.add(fileId) }) return@launch
            val askedClient = client
            try {
                for (wait in FINISHED_RECHECK_DELAYS_MS) {
                    delay(wait)
                    // Po odhlášení patří id jiné databázi.
                    if (client !== askedClient) return@launch
                    val seen = updatesOf(fileId)
                    val current = askedClient.getFile(fileId).toResult()
                        .onFailure { failure -> logger.w { "getFile($fileId) po stažení selhalo: ${failure.message}" } }
                        .getOrNull() ?: return@launch
                    val local = current.local
                    val total = current.size.takeIf { it > 0 } ?: current.expectedSize
                    val stillPending = looksFinished(local.isDownloadingActive, local.isDownloadingCompleted, local.downloadedSize, total)
                    // Předběhl-li dotaz update, platí update a ptá se znovu po další prodlevě.
                    if (!stillPending && publishSnapshot(current, seen)) {
                        logger.d { "Soubor $fileId po stažení: hotovo=${local.isDownloadingCompleted}" }
                        return@launch
                    }
                }
                logger.w { "Soubor $fileId je stažený celý, ale TDLib ho pořád nehlásí jako hotový." }
            } finally {
                mutex.withLock { confirming.remove(fileId) }
            }
        }
    }

    /** Jeden stav na soubor. Vždy pod zámkem — mapa je sdílená mezi odběry a update vláknem. */
    private suspend fun stateOf(fileId: Int): MutableStateFlow<FileState> =
        mutex.withLock { states.getOrPut(fileId) { MutableStateFlow(FileState.Pending) } }

    private companion object {
        const val DEFAULT_PRIORITY = 1

        /** Prodlevy před dotazy na soubor, který je stažený celý, a přesto se ještě „stahuje". */
        val FINISHED_RECHECK_DELAYS_MS = listOf(250L, 1_000L, 3_000L, 10_000L)
    }
}

/**
 * Soubor je stažený celý, a přesto ho TDLib hlásí jako rozestavěný — viz `confirmFinished`.
 * Neznámá velikost (`total` 0) se za hotovou nepovažuje.
 */
internal fun looksFinished(active: Boolean, completed: Boolean, downloadedSize: Long, total: Long): Boolean =
    active && !completed && total > 0 && downloadedSize >= total
