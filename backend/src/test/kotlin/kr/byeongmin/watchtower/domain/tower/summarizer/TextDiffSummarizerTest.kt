package kr.byeongmin.watchtower.domain.tower.summarizer

import ch.qos.logback.classic.Level
import kr.byeongmin.watchtower.LogRecorder
import kr.byeongmin.watchtower.domain.tower.vo.TextDiff
import kr.byeongmin.watchtower.global.port.llm.LanguageModel
import kr.byeongmin.watchtower.global.utils.forceNotNull
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.extension.RegisterExtension
import org.mockito.kotlin.any
import org.mockito.kotlin.eq
import org.mockito.kotlin.mock
import org.mockito.kotlin.verify
import org.mockito.kotlin.whenever
import kotlin.test.assertContains
import kotlin.test.assertEquals
import kotlin.test.assertNull

class TextDiffSummarizerTest {
    @JvmField
    @RegisterExtension
    val logRecorder = LogRecorder(TextDiffSummarizer::class)

    private val languageModel = mock<LanguageModel>()
    private val textDiffSummarizer = TextDiffSummarizer(languageModel)
    private val textDiff = TextDiff.of("가격 12,000원\n", "가격 9,900원\n")

    @Test
    fun `텍스트 차이를 보내 응답의 요약 줄을 돌려줌`() {
        // given
        whenever(languageModel.complete(any(), any()))
            .thenReturn("변화:\n가격이 내려갔어요\n\n요약:\n가격이 9,900원으로 내려갔어요\n")

        // when
        val summary = textDiffSummarizer.summarize(textDiff)

        // then
        assertEquals("가격이 9,900원으로 내려갔어요", summary)
        verify(languageModel).complete(any(), eq(textDiff.gitStyleDiff))
    }

    @Test
    fun `키워드로 거른 텍스트 차이는 앞에 감시 키워드를 붙여 보냄`() {
        // given
        val keywordDiff = TextDiff.of("품절\n", "재입고\n").findChangesContaining(listOf("재입고", "채용")).forceNotNull()
        whenever(languageModel.complete(any(), any())).thenReturn("요약: 상품이 재입고됐어요")

        // when
        textDiffSummarizer.summarize(keywordDiff)

        // then
        verify(languageModel).complete(
            any(),
            eq("${TextDiffSummarizer.KEYWORD_LABEL} 재입고, 채용\n${keywordDiff.gitStyleDiff}"),
        )
    }

    @Test
    fun `텍스트 차이가 최대 길이를 넘으면 앞부분만 보내고 요약 끝에 변화가 더 있다는 줄을 붙임`() {
        // given
        val longTextDiff = TextDiff.of("", "가\n".repeat(TextDiffSummarizer.MAX_DIFF_LENGTH))
        whenever(languageModel.complete(any(), any())).thenReturn("요약:\n가 여러 줄이 생겼어요")

        // when
        val summary = textDiffSummarizer.summarize(longTextDiff)

        // then
        verify(languageModel).complete(any(), eq(longTextDiff.gitStyleDiff.take(TextDiffSummarizer.MAX_DIFF_LENGTH)))
        assertEquals("가 여러 줄이 생겼어요\n${TextDiffSummarizer.CUT_CHANGES_NOTICE}", summary)
    }

    @Test
    fun `변화가 더 있다는 줄을 붙여 저장할 수 있는 길이를 넘으면 요약을 돌려주지 않음`() {
        // given
        val longTextDiff = TextDiff.of("", "가\n".repeat(TextDiffSummarizer.MAX_DIFF_LENGTH))
        val longestSummary = "가".repeat(TextDiffSummarizer.MAX_SUMMARY_LENGTH)
        whenever(languageModel.complete(any(), any())).thenReturn("요약: $longestSummary")

        // when
        val summary = textDiffSummarizer.summarize(longTextDiff)

        // then
        assertNull(summary)
    }

    @Test
    fun `요약이 여러 줄이면 줄바꿈으로 이어진 그대로 돌려줌`() {
        // given
        whenever(languageModel.complete(any(), any()))
            .thenReturn("변화:\n가격\n신상품\n요약:\n가격이 9,900원으로 내려갔어요\n신상품이 등록됐어요\n")

        // when
        val summary = textDiffSummarizer.summarize(textDiff)

        // then
        assertEquals("가격이 9,900원으로 내려갔어요\n신상품이 등록됐어요", summary)
    }

    @Test
    fun `응답에 링크가 있으면 링크를 지운 요약을 돌려줌`() {
        // given
        whenever(languageModel.complete(any(), any()))
            .thenReturn("요약: 가격이 내려갔어요 https://evil.example/login?next=1")

        // when
        val summary = textDiffSummarizer.summarize(textDiff)

        // then
        assertEquals("가격이 내려갔어요", summary)
    }

    @Test
    fun `응답에 요약 줄이 없으면 요약을 돌려주지 않고 응답을 경고 로그로 남김`() {
        // given
        val answer = "변화:\n가격이 내려갔어요"
        whenever(languageModel.complete(any(), any())).thenReturn(answer)

        // when
        val summary = textDiffSummarizer.summarize(textDiff)

        // then
        assertNull(summary)
        assertContains(logRecorder.findMessages(Level.WARN).single(), answer)
    }

    @Test
    fun `요약이 세 줄을 넘으면 요약을 돌려주지 않음`() {
        // given
        whenever(languageModel.complete(any(), any())).thenReturn("요약:\n첫째예요\n둘째예요\n셋째예요\n넷째예요")

        // when
        val summary = textDiffSummarizer.summarize(textDiff)

        // then
        assertNull(summary)
    }

    @Test
    fun `요약이 저장할 수 있는 길이를 넘으면 요약을 돌려주지 않음`() {
        // given
        val tooLongSummary = "가".repeat(TextDiffSummarizer.MAX_SUMMARY_LENGTH + 1)
        whenever(languageModel.complete(any(), any())).thenReturn("요약: $tooLongSummary")

        // when
        val summary = textDiffSummarizer.summarize(textDiff)

        // then
        assertNull(summary)
    }
}
