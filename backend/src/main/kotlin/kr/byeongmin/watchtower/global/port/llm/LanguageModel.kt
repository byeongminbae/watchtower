package kr.byeongmin.watchtower.global.port.llm

interface LanguageModel {
    fun complete(instruction: String, input: String): String
}
