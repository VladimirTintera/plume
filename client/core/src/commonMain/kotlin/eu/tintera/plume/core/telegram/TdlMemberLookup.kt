package eu.tintera.plume.core.telegram

import dev.g000sha256.tdl.TdlClient
import dev.g000sha256.tdl.dto.UserTypeBot
import dev.g000sha256.tdl.toResult

/** Člen a jestli je to bot — obojí z jednoho `getUser`. */
internal suspend fun TdlClient.memberInfo(userId: Long): Pair<SenderInfo, Boolean>? {
    val user = getUser(userId = userId).toResult().getOrNull() ?: return null
    val name = listOf(user.firstName, user.lastName).filter { it.isNotBlank() }.joinToString(" ")
    // Smazaný účet jméno nemá; v seznamu by byl prázdný řádek.
    if (name.isBlank()) return null
    return SenderInfo(id = userId, title = name, avatarFileId = user.profilePhoto?.small?.id) to
        (user.type is UserTypeBot)
}
