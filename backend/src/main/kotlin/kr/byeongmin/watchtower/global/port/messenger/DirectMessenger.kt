package kr.byeongmin.watchtower.global.port.messenger

interface DirectMessenger {
    fun sendMessage(userId: String, content: String)

    fun sendMessageWithImageOrTextOnly(userId: String, content: String, image: ByteArray)
}
