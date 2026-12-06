package kr.byeongmin.watchtower.external.jdk

import kr.byeongmin.watchtower.global.port.dns.DnsResolver
import org.springframework.stereotype.Component
import java.net.InetAddress
import java.net.UnknownHostException

@Component
class InetAddressDnsResolver : DnsResolver {
    override fun resolveAll(host: String): List<InetAddress> {
        return try {
            InetAddress.getAllByName(host).toList()
        } catch (_: UnknownHostException) {
            emptyList()
        } catch (_: SecurityException) {
            emptyList()
        }
    }
}
