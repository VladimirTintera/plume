package eu.tintera.plume.features.media

import eu.tintera.plume.video.VideoFeature
import eu.tintera.plume.video.VideoSupport

/** Platformy prohlížeče médií z `:client:shared` — tentýž přehrávač, jiná zařízení. */
internal enum class PhonePlatform { Android, Ios, Desktop }

/**
 * Co z funkcí videa ([VideoFeature]) má prohlížeč na které platformě. Úplné `when` bez `else`:
 * nová funkce v `:client:video` je chyba překladu, dokud o ní někdo nerozhodne. Liší-li se
 * platformy, řádek je vnořené úplné `when (platform)`. U `NotYet` a `NotApplicable` důvod
 * v komentáři na konci řádku — z toho se generuje `docs/video-funkce.md`
 * (`./gradlew updateCodeHealth`, hlídá `verifyVideoFeatures`).
 */
internal fun phoneVideoSupport(feature: VideoFeature, platform: PhonePlatform): VideoSupport = when (feature) {
    VideoFeature.Seek -> VideoSupport.Yes
    VideoFeature.ScrubPreview -> VideoSupport.Yes
    VideoFeature.DoubleTapSeek -> when (platform) {
        PhonePlatform.Android, PhonePlatform.Ios -> VideoSupport.Yes
        PhonePlatform.Desktop -> VideoSupport.NotApplicable // dvojklik přepíná celou obrazovku okna, skok mají šipky
    }
    VideoFeature.Speed -> VideoSupport.Yes
    VideoFeature.Boost -> VideoSupport.Yes
    VideoFeature.Quality -> VideoSupport.Yes
    VideoFeature.Chapters -> VideoSupport.NotYet // session kapitoly čte, prohlížeč je nekreslí
    VideoFeature.Queue -> VideoSupport.Yes
    VideoFeature.UpNext -> VideoSupport.Yes
    VideoFeature.ResumeHint -> VideoSupport.Yes
    VideoFeature.Title -> VideoSupport.Yes
    VideoFeature.EndsAt -> VideoSupport.Yes
    VideoFeature.WholeFileFallback -> VideoSupport.Yes
    VideoFeature.LinkStart -> VideoSupport.Yes
    VideoFeature.Ads -> VideoSupport.Yes
    VideoFeature.Mute -> VideoSupport.Yes
    VideoFeature.Keys -> VideoSupport.Yes
    VideoFeature.ControlsLock -> VideoSupport.Yes
    VideoFeature.Pip -> VideoSupport.Yes
    VideoFeature.Minimize -> VideoSupport.NotApplicable // místo zmenšení do rohu má obraz v obraze
    VideoFeature.SystemControls -> when (platform) {
        PhonePlatform.Android -> VideoSupport.Yes
        PhonePlatform.Ios -> VideoSupport.NotYet // Now Playing pro video chybí
        PhonePlatform.Desktop -> VideoSupport.NotYet // mediální klávesy a ovládání přehrávání v systému chybí
    }
    VideoFeature.WindowFullscreen -> when (platform) {
        PhonePlatform.Android, PhonePlatform.Ios -> VideoSupport.NotApplicable // aplikace je přes celou obrazovku sama
        PhonePlatform.Desktop -> VideoSupport.Yes
    }
    VideoFeature.Rotation -> when (platform) {
        PhonePlatform.Android -> VideoSupport.Yes
        PhonePlatform.Ios -> VideoSupport.NotYet // vynucení orientace chybí (screenOrientationLockSupported je false)
        PhonePlatform.Desktop -> VideoSupport.NotApplicable // monitor se z aplikace neotáčí
    }
    VideoFeature.Brightness -> when (platform) {
        PhonePlatform.Android, PhonePlatform.Ios -> VideoSupport.Yes
        PhonePlatform.Desktop -> VideoSupport.NotApplicable // jas monitoru aplikace neřídí
    }
    VideoFeature.Volume -> when (platform) {
        PhonePlatform.Android -> VideoSupport.Yes
        PhonePlatform.Ios -> VideoSupport.NotYet // hlasitost tahem chybí (rememberMediaVolume vrací null)
        PhonePlatform.Desktop -> VideoSupport.NotApplicable // myš nemá svislý tah po obrazu; hlasitost je v systému
    }
}
