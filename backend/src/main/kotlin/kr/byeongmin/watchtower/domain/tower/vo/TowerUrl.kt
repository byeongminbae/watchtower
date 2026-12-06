package kr.byeongmin.watchtower.domain.tower.vo

import com.fasterxml.jackson.annotation.JsonCreator
import kr.byeongmin.watchtower.global.port.dns.DnsResolver
import kr.byeongmin.watchtower.global.utils.isNull
import org.springframework.http.HttpStatus
import org.springframework.web.server.ResponseStatusException
import java.net.URI

/**
 * HTTP(S) 스킴과 호스트 형식을 검증한 감시 대상 URL. 외부 주소 여부는 별도로 검사해야함
 *
 * http:// 또는 https:// 스킴과 호스트를 가진 절대 URL 만 허용함
 * DTO 에서 JSON 상으로는 중첩 객체가 아닌 평범한 문자열로 평탄화하여 주고받음
 *
 * @property [value] 팩토리 메서드에서 앞뒤 공백이 제거된 URL 문자열.
 *
 * 역직렬화 시에는 [from] 이 앞뒤 공백을 제거해 인스턴스를 만듦(@JsonCreator)
 * @property [host] 생성 시 스킴/호스트 존재를 검증했으므로 항상 값이 있는 것이 보장됨
 */
@JvmInline
value class TowerUrl private constructor(val value: String) {
    init {
        val url = runCatching { URI(value) }.getOrNull()

        if (url.isNull() || !isHttpScheme(url) || url.host.isNullOrBlank()) {
            throw ResponseStatusException(HttpStatus.BAD_REQUEST, "http:// 또는 https:// 로 시작하는 주소를 입력해 주세요.")
        }
    }

    val host: String
        get() {
            return URI(value).host
        }

    /**
     * 현재 DNS 조회 결과가 비어 있거나 내부 주소를 하나라도 포함하면 거부함
     * 조회 후 실제 접속까지 주소를 고정하지 않으므로 이 검사만으로 DNS rebinding을 막지는 못함
     */
    // 크롤러는 무조건 내부망과 별도로 격리된 네트워크에 분리해야 함
    // 애초에 앱단위에서 검증하더라도 원자적이지 않아서 검증 <-> 요청 사이에 DNS rebinding 이 성공할 수도 있음.
    fun validateIsExternalIp(dnsResolver: DnsResolver) {
        if (!isExternalAddress(dnsResolver)) {
            throw ResponseStatusException(HttpStatus.BAD_REQUEST, "내부망처럼 허용되지 않는 주소는 등록할 수 없어요.")
        }
    }

    fun isExternalAddress(dnsResolver: DnsResolver): Boolean {
        val resolvedAddresses = dnsResolver.resolveAll(host)
        return resolvedAddresses.isNotEmpty() && resolvedAddresses.none {
            it.isAnyLocalAddress ||
                it.isLoopbackAddress ||
                it.isSiteLocalAddress ||
                it.isLinkLocalAddress ||
                it.isMulticastAddress
        }
    }

    private fun isHttpScheme(url: URI): Boolean {
        return url.scheme.equals("http", ignoreCase = true) ||
            url.scheme.equals("https", ignoreCase = true)
    }

    companion object {
        /** 테스트에서도 생성하고 사용해야기도 하고 DnsResolver 를 주입받기도 어려워 보여서 내부망 검사는 여기서 하지 않음 */
        @JvmStatic
        @JsonCreator
        fun from(url: String): TowerUrl {
            return TowerUrl(url.trim())
        }
    }
}
