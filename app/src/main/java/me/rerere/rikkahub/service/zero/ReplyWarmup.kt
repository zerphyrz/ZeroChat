package me.rerere.rikkahub.service.zero

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import me.rerere.ai.provider.ProviderSetting
import me.rerere.common.platform.PlatformHttpClient
import me.rerere.common.platform.PlatformHttpRequest
import java.util.concurrent.ConcurrentHashMap

/**
 * Opens the connection to the contact's provider while the user is still typing, so the first
 * message doesn't have to wait for DNS and the TLS handshake. No key and no chat content is sent.
 */
class ReplyWarmup(
    private val scope: CoroutineScope,
    private val client: PlatformHttpClient,
    private val clock: () -> Long = System::currentTimeMillis,
) {
    private val last = ConcurrentHashMap<String, Long>()

    fun warm(provider: ProviderSetting?) {
        // A proxied request uses its own client, and local providers have nothing to connect to.
        val url = (provider as? ProviderSetting.OpenAI)?.takeIf { it.proxy.isDirect() }?.baseUrl ?: return
        if (!url.startsWith("https://")) return
        val now = clock()
        val previous = last.put(url, now)
        if (previous != null && now - previous < KEEP_WARM_MS) {
            last[url] = previous
            return
        }
        scope.launch(Dispatchers.IO) {
            runCatching { client.execute(PlatformHttpRequest(method = "HEAD", url = url)) }
        }
    }

    private fun me.rerere.ai.provider.ProviderProxy.isDirect() = this is me.rerere.ai.provider.ProviderProxy.None

    private companion object {
        const val KEEP_WARM_MS = 45_000L
    }
}
