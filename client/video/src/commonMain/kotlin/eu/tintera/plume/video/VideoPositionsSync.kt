package eu.tintera.plume.video

import eu.tintera.plume.core.settings.sync.CloudSyncGroup
import eu.tintera.plume.core.settings.sync.SyncEntries
import eu.tintera.plume.core.settings.sync.SyncedGroup
import eu.tintera.plume.core.settings.sync.positionEntries
import eu.tintera.plume.core.settings.sync.positionsWith
import eu.tintera.plume.core.settings.sync.resolvePosition
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

/**
 * Rozkoukaná videa účtu jako skupina synchronizace (`CloudSyncEngine` z `core`) — telefon,
 * desktop, iOS i televize nad svým seznamem pozic ([VideoPositionList]). Video rozkoukané na
 * telefonu tak na televizi pokračuje, a naopak; u pozice změněné na obou stranách vyhraje
 * novější zápis ([resolvePosition]).
 */
class VideoPositionsSync(private val positions: VideoPositionList) : SyncedGroup {
    override val group: CloudSyncGroup = CloudSyncGroup.Positions

    override fun resolve(mine: String, theirs: String): String = resolvePosition(mine, theirs)

    override fun local(accountId: Long): Flow<SyncEntries> = positions.all.map { positionEntries(it, accountId) }

    override suspend fun apply(merged: SyncEntries, local: SyncEntries, accountId: Long) =
        positions.update { current -> positionsWith(merged, current, accountId, snapshot = local) }
}
