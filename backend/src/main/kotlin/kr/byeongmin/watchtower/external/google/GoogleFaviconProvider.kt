package kr.byeongmin.watchtower.external.google

import kr.byeongmin.watchtower.global.port.favicon.FaviconProvider
import org.springframework.stereotype.Component
import org.springframework.web.util.UriComponentsBuilder

@Component
class GoogleFaviconProvider : FaviconProvider {
    override fun findUrl(siteUrl: String): String? {
        val host = try {
            UriComponentsBuilder.fromUriString(siteUrl.trim()).build().host
        } catch (_: IllegalArgumentException) {
            null
        }

        if (host.isNullOrBlank()) {
            return null
        }

        val faviconSizePixels = 128
        val maxFaviconUrlLength = 255
        return UriComponentsBuilder.fromUriString("https://www.google.com/s2/favicons")
            .queryParam("domain", host)
            .queryParam("sz", faviconSizePixels)
            .build()
            .encode()
            .toUriString()
            .takeIf { it.length <= maxFaviconUrlLength }
    }
}
