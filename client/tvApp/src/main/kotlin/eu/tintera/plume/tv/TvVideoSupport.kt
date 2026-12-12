package eu.tintera.plume.tv

import eu.tintera.plume.video.VideoFeature
import eu.tintera.plume.video.VideoSupport

/**
 * Co z funkcí videa ([VideoFeature]) má přehrávač televize. Úplné `when` bez `else`: nová funkce
 * v `:client:video` je chyba překladu, dokud o ní někdo nerozhodne. U `NotYet` a `NotApplicable`
 * důvod v komentáři na konci řádku — z toho se generuje `docs/video-funkce.md`
 * (`./gradlew updateCodeHealth`, hlídá `verifyVideoFeatures`).
 */
internal fun tvVideoSupport(feature: VideoFeature): VideoSupport = when (feature) {
    VideoFeature.Seek -> VideoSupport.Yes
    VideoFeature.ScrubPreview -> VideoSupport.Yes
    VideoFeature.DoubleTapSeek -> VideoSupport.NotApplicable // ovladač nemá dotyk
    VideoFeature.Speed -> VideoSupport.Yes
    VideoFeature.Boost -> VideoSupport.Yes
    VideoFeature.Quality -> VideoSupport.Yes
    VideoFeature.Chapters -> VideoSupport.Yes
    VideoFeature.Queue -> VideoSupport.Yes
    VideoFeature.UpNext -> VideoSupport.Yes
    VideoFeature.ResumeHint -> VideoSupport.Yes
    VideoFeature.Title -> VideoSupport.Yes
    VideoFeature.EndsAt -> VideoSupport.Yes
    VideoFeature.WholeFileFallback -> VideoSupport.Yes
    VideoFeature.LinkStart -> VideoSupport.NotApplicable // na čas v textu se ovladačem neťuká, čas z popisu nesou kapitoly
    VideoFeature.Ads -> VideoSupport.NotYet // reklamy ve videu jen v prohlížeči telefonu
    VideoFeature.Mute -> VideoSupport.NotApplicable // hlasitost řídí televize ovladačem
    VideoFeature.Keys -> VideoSupport.Yes
    VideoFeature.ControlsLock -> VideoSupport.NotApplicable // na ovladač se omylem nesahá
    VideoFeature.Pip -> VideoSupport.NotApplicable // místo okénka zmenšení do rohu
    VideoFeature.Minimize -> VideoSupport.Yes
    VideoFeature.SystemControls -> VideoSupport.Yes
    VideoFeature.WindowFullscreen -> VideoSupport.NotApplicable // aplikace je přes celou obrazovku sama
    VideoFeature.Rotation -> VideoSupport.NotApplicable // televize se neotáčí
    VideoFeature.Brightness -> VideoSupport.NotApplicable // jas řídí televize
    VideoFeature.Volume -> VideoSupport.NotApplicable // hlasitost řídí televize ovladačem
}
