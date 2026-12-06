package kr.byeongmin.watchtower.global.port.account

interface AccountProvider {
    fun fetchAccount(accessToken: String): ProviderAccount

    fun allowDirectMessages(accountId: String, accessToken: String)
}
