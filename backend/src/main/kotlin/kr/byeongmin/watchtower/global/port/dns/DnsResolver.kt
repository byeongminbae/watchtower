package kr.byeongmin.watchtower.global.port.dns

import java.net.InetAddress

/** DNS 주소에 등록된 IP 주소를 조회함 */
interface DnsResolver {
    /** @return 조회에 실패하거나 시큐리티 이슈로 실패시 빈 리스트 */
    fun resolveAll(host: String): List<InetAddress>
}
