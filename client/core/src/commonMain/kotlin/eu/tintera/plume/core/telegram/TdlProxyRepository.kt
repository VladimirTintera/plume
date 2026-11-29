package eu.tintera.plume.core.telegram

import dev.g000sha256.tdl.TdlClient
import dev.g000sha256.tdl.dto.AddedProxy
import dev.g000sha256.tdl.dto.Proxy
import dev.g000sha256.tdl.dto.ProxyType
import dev.g000sha256.tdl.dto.ProxyTypeHttp
import dev.g000sha256.tdl.dto.ProxyTypeMtproto
import dev.g000sha256.tdl.dto.ProxyTypeSocks5
import dev.g000sha256.tdl.dto.ProxyTypeWeb
import dev.g000sha256.tdl.toResult
import kotlin.math.roundToInt

/** Proxy nad TDLib. Komentář k proxy (`comment`) aplikace nenabízí a posílá prázdný. */
class TdlProxyRepository(
    private val holder: TelegramClientHolder,
    private val carrierHost: WebProxyCarrierHost = NoWebProxyCarrierHost,
) : ProxyRepository {

    override val webProxySupported: Boolean get() = carrierHost.supported

    private val client: TdlClient get() = holder.client

    override suspend fun proxies(): Result<List<SavedProxy>> =
        client.getProxies().toResult().map { result -> result.proxies.mapNotNull { it.toSaved() } }

    override suspend fun add(config: ProxyConfig, enable: Boolean): Result<Unit> =
        client.addProxy(proxy = config.toTdl(), enable = enable, comment = "").toResult().map { }

    override suspend fun edit(id: Int, config: ProxyConfig, enable: Boolean): Result<Unit> =
        client.editProxy(proxyId = id, proxy = config.toTdl(), enable = enable, comment = "").toResult().map { }

    override suspend fun enable(id: Int): Result<Unit> =
        client.enableProxy(proxyId = id).toResult().map { }

    override suspend fun disable(): Result<Unit> =
        client.disableProxy().toResult().map { }

    override suspend fun remove(id: Int): Result<Unit> =
        client.removeProxy(proxyId = id).toResult().map { }

    override suspend fun ping(config: ProxyConfig): Result<Int> =
        client.pingProxy(proxy = config.toTdl()).toResult().map { (it.seconds * 1000).roundToInt() }
}

private fun AddedProxy.toSaved(): SavedProxy? = SavedProxy(
    id = id,
    config = proxy.toDomain() ?: return null,
    enabled = isEnabled,
    lastUsedDate = lastUsedDate.toLong(),
)

/**
 * Proxy z TDLib. Webová (`ProxyTypeWeb`) jde přes přenosovou stránku ve skrytém WebView
 * ([TdlWebProxyCarriers]); kde ji platforma neumí, nosič se odmítne a spojení přes ni neprojde.
 */
private fun Proxy.toDomain(): ProxyConfig? = ProxyConfig(
    server = server,
    port = port,
    kind = when (val type: ProxyType = type) {
        is ProxyTypeMtproto -> ProxyKind.Mtproto(type.secret)
        is ProxyTypeSocks5 -> ProxyKind.Socks5(type.username, type.password)
        is ProxyTypeHttp -> ProxyKind.Http(type.username, type.password, type.httpOnly)
        is ProxyTypeWeb -> ProxyKind.Web(secret = type.secret, path = type.path)
    },
)

internal fun ProxyConfig.toTdl() = Proxy(
    server = server.trim(),
    port = port,
    type = when (kind) {
        is ProxyKind.Mtproto -> ProxyTypeMtproto(secret = kind.secret.trim())
        is ProxyKind.Socks5 -> ProxyTypeSocks5(username = kind.username, password = kind.password)
        is ProxyKind.Http -> ProxyTypeHttp(username = kind.username, password = kind.password, httpOnly = kind.httpOnly)
        is ProxyKind.Web -> ProxyTypeWeb(path = kind.path.trim().trim('/'), secret = kind.secret.trim())
    },
)

/** Proxy z odkazu (`InternalLinkTypeProxy`). */
internal fun Proxy.toProxyConfig(): ProxyConfig? = toDomain()
