package eu.tintera.plume.core.ui

import kotlinx.cinterop.CValue
import kotlinx.cinterop.ExperimentalForeignApi
import platform.AVFoundation.AVAssetTrack
import platform.AVFoundation.AVMutableVideoComposition
import platform.AVFoundation.AVMutableVideoCompositionInstruction
import platform.AVFoundation.AVMutableVideoCompositionLayerInstruction
import platform.CoreGraphics.CGAffineTransform
import platform.CoreGraphics.CGSizeMake
import platform.CoreMedia.CMTime
import platform.CoreMedia.CMTimeMake
import platform.CoreMedia.CMTimeRangeMake

/**
 * Video kompozice, která [track] vykreslí transformací [transform] (otočení, posun výřezu,
 * zmenšení) do čtverce o straně [edge] po dobu [duration], 30 snímků za vteřinu. Skládá ji
 * kolečko (`VideoNoteCamera`) i profilové video ([ProfileVideo]) před exportem.
 */
@OptIn(ExperimentalForeignApi::class)
internal fun squareVideoComposition(
    track: AVAssetTrack,
    transform: CValue<CGAffineTransform>,
    edge: Double,
    duration: CValue<CMTime>,
): AVMutableVideoComposition {
    val start = CMTimeMake(value = 0, timescale = 1)
    val layer = AVMutableVideoCompositionLayerInstruction.videoCompositionLayerInstructionWithAssetTrack(track)
    layer.setTransform(transform, atTime = start)
    val instruction = AVMutableVideoCompositionInstruction()
    instruction.setTimeRange(CMTimeRangeMake(start, duration))
    instruction.setLayerInstructions(listOf(layer))
    val composition = AVMutableVideoComposition()
    composition.setRenderSize(CGSizeMake(edge, edge))
    composition.setFrameDuration(CMTimeMake(value = 1, timescale = SQUARE_VIDEO_FRAME_RATE))
    composition.setInstructions(listOf(instruction))
    return composition
}

private const val SQUARE_VIDEO_FRAME_RATE = 30
