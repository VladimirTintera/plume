package eu.tintera.plume.core.telegram

import dev.g000sha256.tdl.dto.ChatType
import dev.g000sha256.tdl.dto.ChatTypeBasicGroup
import dev.g000sha256.tdl.dto.ChatTypeSecret
import dev.g000sha256.tdl.dto.ChatTypeSupergroup
import dev.g000sha256.tdl.dto.Update
import dev.g000sha256.tdl.dto.UpdateBasicGroup
import dev.g000sha256.tdl.dto.UpdateChatBlockList
import dev.g000sha256.tdl.dto.UpdateChatEmojiStatus
import dev.g000sha256.tdl.dto.UpdateChatMessageAutoDeleteTime
import dev.g000sha256.tdl.dto.UpdateChatPhoto
import dev.g000sha256.tdl.dto.UpdateChatTitle
import dev.g000sha256.tdl.dto.UpdateSecretChat
import dev.g000sha256.tdl.dto.UpdateSupergroup
import dev.g000sha256.tdl.dto.UpdateUser
import dev.g000sha256.tdl.dto.UpdateUserFullInfo

/** Update, po kterém se profil chatu [chatId] čte znovu (viz `TdlProfileRepository.profileUpdates`). */
internal fun Update.changesProfile(chatId: Long, type: ChatType, userId: Long?): Boolean = when (this) {
    is UpdateChatTitle -> this.chatId == chatId
    is UpdateChatPhoto -> this.chatId == chatId
    is UpdateChatEmojiStatus -> this.chatId == chatId
    is UpdateChatMessageAutoDeleteTime -> this.chatId == chatId
    is UpdateUser -> userId != null && user.id == userId
    is UpdateUserFullInfo -> userId != null && this.userId == userId
    // Zablokování, i z jiného zařízení. `UserFullInfo.blockList` se tím změní, ale
    // jestli TDLib pošle i `updateUserFullInfo`, dokumentace neslibuje.
    is UpdateChatBlockList -> userId != null && (this.chatId == userId || this.chatId == chatId)
    is UpdateSecretChat -> type is ChatTypeSecret && secretChat.id == type.secretChatId
    is UpdateBasicGroup -> type is ChatTypeBasicGroup && basicGroup.id == type.basicGroupId
    is UpdateSupergroup -> type is ChatTypeSupergroup && supergroup.id == type.supergroupId
    else -> false
}
