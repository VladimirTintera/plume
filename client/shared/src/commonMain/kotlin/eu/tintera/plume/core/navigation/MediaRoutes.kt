package eu.tintera.plume.core.navigation

import eu.tintera.plume.core.telegram.NO_ARTICLE_MEDIA
import eu.tintera.plume.core.telegram.NO_POLL_MEDIA

/**
 * Stránky prohlížeče jsou zprávy chatu [MediaRoute.chatId] — jde na ně skočit v konverzaci.
 * Profilovky, příběh a reklama zprávou nejsou; příloha ankety a článku se otvírá z té zprávy
 * a stránky nesou její id.
 */
val MediaRoute.showsChatMessages: Boolean
    get() = !profilePhotos && storyId == NO_STORY && !sponsored &&
        pollMedia == NO_POLL_MEDIA && articleMedia == NO_ARTICLE_MEDIA
