package eu.tintera.plume.core.telegram

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertSame

/**
 * Mechanismus opravy nad tabulkou, kterou měla do wrapperu 17.0.0 (`gift.background`), a skutečná
 * tabulka (`communityFullInfo.photo` od wrapperu 18.0.0, `linkPreviewTypeApp.photo`).
 */
class TdlibJsonRepairTest {

    private val giftDefaults = mapOf(
        "gift" to mapOf(
            "background" to buildJsonObject {
                put("@type", "giftBackground")
                put("center_color", 0)
                put("edge_color", 0)
                put("text_color", 0)
            },
        ),
    )

    private fun repair(json: String) = TdlibJsonRepair.repair(json, giftDefaults)

    // Tvar odpovědi na getAvailableGifts, se kterým tdl-coroutines 15.0.0 shodil aplikaci.
    private val availableGifts =
        """{"@type":"availableGifts","gifts":[""" +
            """{"@type":"availableGift","gift":{"@type":"gift","id":"5170145012310081615",""" +
            """"star_count":15,"has_colors":false},"resale_count":0},""" +
            """{"@type":"availableGift","gift":{"@type":"gift","id":"5170233102089322756",""" +
            """"star_count":25,"background":{"@type":"giftBackground","center_color":1,""" +
            """"edge_color":2,"text_color":3}},"resale_count":0}],"@client_id":1,"@extra":7}"""

    @Test
    fun darekBezPozadiDostaneVychoziPozadi() {
        val gifts = Json.parseToJsonElement(repair(availableGifts))
            .jsonObject.getValue("gifts").jsonArray
            .map { it.jsonObject.getValue("gift").jsonObject }

        val doplnene = gifts[0].getValue("background").jsonObject
        assertEquals("giftBackground", doplnene.getValue("@type").jsonPrimitive.content)
        assertEquals("0", doplnene.getValue("center_color").jsonPrimitive.content)
        // Pozadí, které TDLib poslal, zůstane, jak bylo.
        assertEquals("1", gifts[1].getValue("background").jsonObject.getValue("center_color").jsonPrimitive.content)
    }

    @Test
    fun zbytekOdpovediZustaneBezeZmeny() {
        val repaired = Json.parseToJsonElement(repair(availableGifts)).jsonObject
        // int64 chodí jako řetězec a nesmí se cestou převést na číslo.
        assertEquals(
            "\"5170145012310081615\"",
            repaired.getValue("gifts").jsonArray[0].jsonObject.getValue("gift").jsonObject.getValue("id").toString(),
        )
        assertEquals("7", repaired.getValue("@extra").jsonPrimitive.content)
        assertEquals(
            Json.parseToJsonElement(availableGifts).jsonObject.keys,
            repaired.keys,
        )
    }

    /** Běžná odpověď se neparsuje: projde ta samá instance. */
    @Test
    fun odpovedBezDarkuProjdeNetknuta() {
        val json = """{"@type":"updateChatTitle","chat_id":1,"title":"gift"}"""
        assertSame(json, repair(json))
    }

    /** `giftBackground` samotný není dárek. */
    @Test
    fun jinyTypSeStejnymZacatkemSeNeopravuje() {
        val json = """{"@type":"giftBackground","center_color":1,"edge_color":2,"text_color":3}"""
        assertSame(json, repair(json))
    }

    @Test
    fun uplnyDarekSeNeprepisuje() {
        val json = """{"@type":"gift","background":{"@type":"giftBackground","center_color":5}}"""
        assertSame(json, repair(json))
    }

    /** Chyba opravy nesmí vyletět: na přijímacím vlákně by shodila aplikaci. */
    @Test
    fun rozbityJsonProjdeBezVyjimky() {
        val json = """{"@type":"gift","id":"""
        assertSame(json, repair(json))
    }

    /** Dárek uvnitř zprávy, tedy cesta, kterou by spadl skutečný chat s dárkem. */
    @Test
    fun darekVeZpraveSeOpravi() {
        val message =
            """{"@type":"message","id":1048576,"content":{"@type":"messageGift",""" +
                """"gift":{"@type":"gift","id":"1","star_count":50},"text":{"@type":"formattedText","text":""}}}"""
        val gift = Json.parseToJsonElement(repair(message))
            .jsonObject.getValue("content").jsonObject.getValue("gift").jsonObject
        assertEquals("giftBackground", gift.getValue("background").jsonObject.getValue("@type").jsonPrimitive.content)
    }

    /** Dárek bez pozadí skutečná tabulka neopravuje — wrapper ho od 17.0.0 přečte sám. */
    @Test
    fun skutecnaTabulkaDarekNeopravuje() {
        assertSame(availableGifts, TdlibJsonRepair.repair(availableGifts))
    }

    // Tvar updatu, se kterým wrapper 18.0.0 shodil desktop po založení komunity bez fotky.
    private val communityFullInfoWithoutPhoto =
        """{"@type":"updateCommunityFullInfo","community_id":"1093171477912","community_full_info":""" +
            """{"@type":"communityFullInfo","chats":[{"@type":"communityChat","chat_id":-1003947595419,""" +
            """"can_view_history":true,"is_hidden":false}],"administrator_count":1,"banned_count":0,""" +
            """"add_chat_request_count":0,"notification_settings":{"@type":"chatNotificationSettings"}},""" +
            """"@client_id":1}"""

    @Test
    fun komunitaBezFotkyDostanePrazdnouFotku() {
        val info = Json.parseToJsonElement(TdlibJsonRepair.repair(communityFullInfoWithoutPhoto))
            .jsonObject.getValue("community_full_info").jsonObject

        val photo = info.getValue("photo").jsonObject
        assertEquals("chatPhoto", photo.getValue("@type").jsonPrimitive.content)
        // Pole, která wrapper u chatPhoto čte jako povinná: id, added_date, sizes.
        assertEquals("0", photo.getValue("id").jsonPrimitive.content)
        assertEquals("0", photo.getValue("added_date").jsonPrimitive.content)
        assertEquals(0, photo.getValue("sizes").jsonArray.size)
        // Zbytek zůstane, jak ho TDLib poslal.
        assertEquals("1", info.getValue("administrator_count").jsonPrimitive.content)
        assertEquals(1, info.getValue("chats").jsonArray.size)
    }

    @Test
    fun komunitaSFotkouSeNeprepisuje() {
        val json = """{"@type":"communityFullInfo","photo":{"@type":"chatPhoto","id":"5","added_date":1,"sizes":[]}}"""
        assertSame(json, TdlibJsonRepair.repair(json))
    }

    /** `community` (bez full info) fotku nullable má a opravou neprochází. */
    @Test
    fun komunitaBezFullInfoSeNeopravuje() {
        val json = """{"@type":"updateCommunity","community":{"@type":"community","id":"1","name":"x"}}"""
        assertSame(json, TdlibJsonRepair.repair(json))
    }

    // Náhled odkazu na aplikaci bez obrázku: TDLib pole `photo` vynechá (`get_photo_object`
    // vrací pro prázdnou fotku nullptr), wrapper ho čte jako povinné.
    private val appLinkPreviewWithoutPhoto =
        """{"@type":"message","id":1048576,"content":{"@type":"messageText","text":""" +
            """{"@type":"formattedText","text":"https://apps.apple.com/app/id1","entities":[]},""" +
            """"link_preview":{"@type":"linkPreview","url":"https://apps.apple.com/app/id1",""" +
            """"type":{"@type":"linkPreviewTypeApp"}}}}"""

    @Test
    fun nahledAplikaceBezFotkyDostanePrazdnouFotku() {
        val type = Json.parseToJsonElement(TdlibJsonRepair.repair(appLinkPreviewWithoutPhoto))
            .jsonObject.getValue("content").jsonObject
            .getValue("link_preview").jsonObject.getValue("type").jsonObject

        val photo = type.getValue("photo").jsonObject
        assertEquals("photo", photo.getValue("@type").jsonPrimitive.content)
        // Pole, která wrapper u photo čte jako povinná: has_stickers, sizes.
        assertEquals("false", photo.getValue("has_stickers").jsonPrimitive.content)
        assertEquals(0, photo.getValue("sizes").jsonArray.size)
    }

    @Test
    fun nahledAplikaceSFotkouSeNeprepisuje() {
        val json = """{"@type":"linkPreviewTypeApp","photo":{"@type":"photo","has_stickers":false,"sizes":[]}}"""
        assertSame(json, TdlibJsonRepair.repair(json))
    }
}
