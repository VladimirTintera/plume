package eu.tintera.plume.core.telegram

import dev.g000sha256.tdl.dto.InputFileLocal
import dev.g000sha256.tdl.dto.InputStoryContent
import dev.g000sha256.tdl.dto.InputStoryContentPhoto
import dev.g000sha256.tdl.dto.InputStoryContentVideo

/** Příběh i ukázka mini aplikace bota (`addBotMediaPreview`) berou tentýž obsah. */
internal fun StoryMedia.toInput(): InputStoryContent = when (this) {
    is StoryMedia.Photo -> InputStoryContentPhoto(photo = InputFileLocal(path = path), addedStickerFileIds = intArrayOf())
    is StoryMedia.Video -> InputStoryContentVideo(
        video = InputFileLocal(path = path),
        addedStickerFileIds = intArrayOf(),
        duration = durationSeconds,
        coverFrameTimestamp = coverSeconds,
        isAnimation = !hasAudio,
    )
}
