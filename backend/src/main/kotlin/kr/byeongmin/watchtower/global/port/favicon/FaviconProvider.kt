package kr.byeongmin.watchtower.global.port.favicon

interface FaviconProvider {
    /** @return 호스트를 추출할 수 없거나 생성 URL이 저장 길이 제한을 넘으면 null */
    fun findUrl(siteUrl: String): String?
}
