package kr.byeongmin.watchtower.global.port.messenger

interface DirectMessenger {
    fun sendMessage(userId: String, content: String)

    fun sendMessageWithImagesOrTextOnly(userId: String, content: String, images: List<ByteArray>)
}
