package kr.byeongmin.watchtower.domain.tower.controller

import kr.byeongmin.watchtower.domain.tower.dto.HotTowerResponseDto
import kr.byeongmin.watchtower.domain.tower.dto.KeywordConditionCreateRequestDto
import kr.byeongmin.watchtower.domain.tower.dto.KeywordConditionResponseDto
import kr.byeongmin.watchtower.domain.tower.dto.TowerCreateRequestDto
import kr.byeongmin.watchtower.domain.tower.dto.TowerResponseDto
import kr.byeongmin.watchtower.domain.tower.dto.TowerSnapshotResponseDto
import kr.byeongmin.watchtower.domain.tower.dto.TowerUpdateRequestDto
import kr.byeongmin.watchtower.domain.tower.enums.CrawlerResultCode
import kr.byeongmin.watchtower.domain.tower.enums.PresenceChange
import kr.byeongmin.watchtower.domain.tower.enums.TowerStatus
import kr.byeongmin.watchtower.domain.tower.service.HotTowerService
import kr.byeongmin.watchtower.domain.tower.service.TowerService
import kr.byeongmin.watchtower.domain.tower.vo.Keyword
import kr.byeongmin.watchtower.domain.tower.vo.TowerName
import kr.byeongmin.watchtower.domain.tower.vo.TowerUrl
import kr.byeongmin.watchtower.global.security.MemberIdArgumentResolver
import kr.byeongmin.watchtower.global.security.MemberPrinciple
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.mockito.kotlin.any
import org.mockito.kotlin.eq
import org.mockito.kotlin.mock
import org.mockito.kotlin.verify
import org.mockito.kotlin.verifyNoInteractions
import org.mockito.kotlin.whenever
import org.springframework.http.HttpHeaders
import org.springframework.http.MediaType
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken
import org.springframework.security.core.context.SecurityContextHolder
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put
import org.springframework.test.web.servlet.result.MockMvcResultMatchers.content
import org.springframework.test.web.servlet.result.MockMvcResultMatchers.header
import org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath
import org.springframework.test.web.servlet.result.MockMvcResultMatchers.status
import org.springframework.test.web.servlet.setup.MockMvcBuilders
import tools.jackson.module.kotlin.jacksonObjectMapper
import java.time.Duration
import java.time.LocalDateTime

class TowerControllerTest {
    private val objectMapper = jacksonObjectMapper()

    private val towerService = mock<TowerService>()
    private val hotService = mock<HotTowerService>()
    private val mvc = MockMvcBuilders
        .standaloneSetup(TowerController(towerService, hotService))
        .setCustomArgumentResolvers(MemberIdArgumentResolver())
        .build()
    private val towerResponseDto = TowerResponseDto(
        id = 7L,
        name = "재고 감시",
        url = "https://example.com/products",
        fetchInterval = Duration.ofMinutes(10),
        includeInStat = true,
        detectTextChange = true,
        detectImageChange = false,
        ignoreDateTime = false,
        detectionAreaSelector = null,
        status = TowerStatus.READY,
        faviconUrl = "https://example.com/favicon.ico",
        lastFetchedAt = LocalDateTime.of(2026, 10, 20, 12, 34, 56),
        lastCrawlerResultCode = CrawlerResultCode.FETCHED,
        lastNotifiedAt = LocalDateTime.of(2026, 10, 20, 12, 35, 6),
        latestAiSummary = "재입고됨",
    )

    @BeforeEach
    fun authenticate() {
        SecurityContextHolder.getContext().authentication = UsernamePasswordAuthenticationToken.authenticated(
            MemberPrinciple(21L, "NORMAL"),
            null,
            emptyList(),
        )
    }

    @AfterEach
    fun clearAuthentication() {
        SecurityContextHolder.clearContext()
    }

    @Test
    fun `로그인한 회원의 타워 등록 요청을 처리할 수 있음`() {
        // when
        val result = mvc.perform(
            post("/api/v1/towers")
                .contentType(MediaType.APPLICATION_JSON)
                .content(
                    objectMapper.writeValueAsBytes(
                        TowerCreateRequestDto(
                            name = TowerName("재고"),
                            url = TowerUrl.from("https://example.com"),
                            fetchInterval = Duration.ofMinutes(10),
                            includeInStat = true,
                            conditions = listOf(
                                KeywordConditionCreateRequestDto(Keyword("재입고"), PresenceChange.APPEAR),
                            ),
                        ),
                    ),
                ),
        )

        // then
        result
            .andExpect(status().isOk)

        verify(towerService).createTower(
            memberId = 21L,
            towerCreateRequestDto = TowerCreateRequestDto(
                name = TowerName("재고"),
                url = TowerUrl.from("https://example.com"),
                fetchInterval = Duration.ofMinutes(10),
                includeInStat = true,
                conditions = listOf(KeywordConditionCreateRequestDto(Keyword("재입고"), PresenceChange.APPEAR)),
            ),
        )
    }

    @Test
    fun `타워 상세에서 수집 주기와 운영 상태와 마지막 변경의 AI 요약을 확인할 수 있음`() {
        // given
        whenever(towerService.getTower(21L, 7L))
            .thenReturn(towerResponseDto)

        // when
        val result = mvc.perform(get("/api/v1/towers/7"))

        // then
        result
            .andExpect(status().isOk)
            .andExpect(jsonPath("$.id").value(7))
            .andExpect(jsonPath("$.fetchInterval").value("PT10M"))
            .andExpect(jsonPath("$.status").value(TowerStatus.READY.name))
            .andExpect(jsonPath("$.latestAiSummary").value("재입고됨"))
    }

    @Test
    fun `타워 이름과 수집 주기와 키워드 조건을 바꿀 수 있음`() {
        // given
        whenever(towerService.updateTower(eq(21L), eq(7L), any()))
            .thenReturn(
                towerResponseDto.copy(
                    name = "배송 감시",
                    fetchInterval = Duration.ofMinutes(15),
                    includeInStat = false,
                    detectTextChange = true,
                    detectImageChange = false,
                    ignoreDateTime = false,
                    detectionAreaSelector = null,
                ),
            )

        // when
        val result = mvc.perform(
            put("/api/v1/towers/7")
                .contentType(MediaType.APPLICATION_JSON)
                .content(
                    objectMapper.writeValueAsBytes(
                        TowerUpdateRequestDto(
                            name = TowerName("배송 감시"),
                            fetchInterval = Duration.ofMinutes(15),
                            includeInStat = false,
                            detectTextChange = false,
                            detectImageChange = true,
                            ignoreDateTime = true,
                            detectionAreaSelector = null,
                            conditions = listOf(
                                KeywordConditionCreateRequestDto(Keyword("재입고"), PresenceChange.APPEAR),
                            ),
                        ),
                    ),
                ),
        )

        // then
        result
            .andExpect(status().isOk)
            .andExpect(jsonPath("$.name").value("배송 감시"))
            .andExpect(jsonPath("$.fetchInterval").value("PT15M"))

        verify(towerService).updateTower(
            memberId = 21L,
            towerId = 7L,
            towerUpdateRequestDto = TowerUpdateRequestDto(
                name = TowerName("배송 감시"),
                fetchInterval = Duration.ofMinutes(15),
                includeInStat = false,
                detectTextChange = false,
                detectImageChange = true,
                ignoreDateTime = true,
                detectionAreaSelector = null,
                conditions = listOf(KeywordConditionCreateRequestDto(Keyword("재입고"), PresenceChange.APPEAR)),
            ),
        )
    }

    @Test
    fun `타워를 삭제할 수 있음`() {
        // when
        val result = mvc.perform(delete("/api/v1/towers/7"))

        // then
        result
            .andExpect(status().isOk)

        verify(towerService).deleteTower(memberId = 21L, towerId = 7L)
    }

    @Test
    fun `크롤링에 실패한 타워를 재시도하면 바뀐 타워 상태를 응답함`() {
        // given
        whenever(towerService.retryCrawl(21L, 7L))
            .thenReturn(towerResponseDto.copy(status = TowerStatus.RUNNING))

        // when
        val result = mvc.perform(post("/api/v1/towers/7/crawl-retry"))

        // then
        result
            .andExpect(status().isOk)
            .andExpect(jsonPath("$.status").value(TowerStatus.RUNNING.name))

        verify(towerService).retryCrawl(memberId = 21L, towerId = 7L)
    }

    @Test
    fun `타워를 일시정지하면 바뀐 타워 상태를 응답함`() {
        // given
        whenever(towerService.pauseTower(21L, 7L))
            .thenReturn(towerResponseDto.copy(status = TowerStatus.PAUSED))

        // when
        val result = mvc.perform(post("/api/v1/towers/7/pause"))

        // then
        result
            .andExpect(status().isOk)
            .andExpect(jsonPath("$.status").value(TowerStatus.PAUSED.name))

        verify(towerService).pauseTower(memberId = 21L, towerId = 7L)
    }

    @Test
    fun `일시정지한 타워를 다시 시작하면 바뀐 타워 상태를 응답함`() {
        // given
        whenever(towerService.resumeTower(21L, 7L))
            .thenReturn(towerResponseDto.copy(status = TowerStatus.READY))

        // when
        val result = mvc.perform(post("/api/v1/towers/7/resume"))

        // then
        result
            .andExpect(status().isOk)
            .andExpect(jsonPath("$.status").value(TowerStatus.READY.name))

        verify(towerService).resumeTower(memberId = 21L, towerId = 7L)
    }

    @Test
    fun `타워에 등록된 감지 조건 목록을 조회할 수 있음`() {
        // given
        whenever(towerService.getDetectionConditions(21L, 7L)).thenReturn(
            listOf(KeywordConditionResponseDto(id = 2L, keyword = "품절", satisfiedWhen = PresenceChange.DISAPPEAR)),
        )

        // when
        val result = mvc.perform(get("/api/v1/towers/7/conditions"))

        // then
        result
            .andExpect(status().isOk)
            .andExpect(jsonPath("$[0].id").value(2))
    }

    @Test
    fun `타워의 변경 기록에서 감지 시각과 칠한 스크린샷 여부와 변경 요약 및 알림 시각을 확인할 수 있음`() {
        // given
        whenever(towerService.getTowerChangedSnapshots(21L, 7L)).thenReturn(
            listOf(
                TowerSnapshotResponseDto(
                    id = 41L,
                    detectedAt = LocalDateTime.of(2026, 10, 20, 12, 30, 1),
                    hasHighlightedScreenshot = true,
                    hasPreviousHighlightedScreenshot = true,
                    hasChangeOutsideScreenshot = true,
                    hasDifferentText = true,
                    hasDifferentImage = true,
                    aiDiffSummary = "상품이 재입고됨",
                    notifiedAt = LocalDateTime.of(2026, 10, 20, 12, 35, 6),
                ),
            ),
        )

        // when
        val result = mvc.perform(get("/api/v1/towers/7/snapshots"))

        // then
        result
            .andExpect(status().isOk)
            .andExpect(jsonPath("$[0].id").value(41))
            .andExpect(jsonPath("$[0].detectedAt").value("2026-10-20T12:30:01"))
            .andExpect(jsonPath("$[0].hasHighlightedScreenshot").value(true))
            .andExpect(jsonPath("$[0].hasPreviousHighlightedScreenshot").value(true))
            .andExpect(jsonPath("$[0].hasChangeOutsideScreenshot").value(true))
            .andExpect(jsonPath("$[0].hasDifferentText").value(true))
            .andExpect(jsonPath("$[0].hasDifferentImage").value(true))
            .andExpect(jsonPath("$[0].aiDiffSummary").value("상품이 재입고됨"))
            .andExpect(jsonPath("$[0].notifiedAt").value("2026-10-20T12:35:06"))
    }

    @Test
    fun `칠한 스크린샷은 브라우저가 보관 기간 동안 다시 받지 않도록 PNG 로 내려줌`() {
        // given
        val png = byteArrayOf(1, 2, 3)
        whenever(towerService.getCurrentHighlightedScreenshotBytes(21L, 7L, 41L)).thenReturn(png)

        // when
        val result = mvc.perform(get("/api/v1/towers/7/snapshots/41/screenshot"))

        // then
        result
            .andExpect(status().isOk)
            .andExpect(content().contentType(MediaType.IMAGE_PNG))
            .andExpect(content().bytes(png))
            .andExpect(header().string(HttpHeaders.CACHE_CONTROL, "max-age=604800, private"))
    }

    @Test
    fun `사라진 곳을 칠한 스크린샷도 브라우저가 보관 기간 동안 다시 받지 않도록 PNG 로 내려줌`() {
        // given
        val png = byteArrayOf(4, 5, 6)
        whenever(towerService.getPreviousHighlightedScreenshotBytes(21L, 7L, 41L)).thenReturn(png)

        // when
        val result = mvc.perform(get("/api/v1/towers/7/snapshots/41/previous-screenshot"))

        // then
        result
            .andExpect(status().isOk)
            .andExpect(content().contentType(MediaType.IMAGE_PNG))
            .andExpect(content().bytes(png))
            .andExpect(header().string(HttpHeaders.CACHE_CONTROL, "max-age=604800, private"))
    }

    @Test
    fun `인기 타워 목록에서 사이트의 변경 횟수를 확인할 수 있음`() {
        // given
        whenever(hotService.getTrendingTowers())
            .thenReturn(
                listOf(
                    HotTowerResponseDto(
                        domain = "example.com",
                        url = "https://example.com",
                        detectionCount = 12,
                    ),
                ),
            )

        // when
        val result = mvc
            .perform(get("/api/v1/towers/trending"))

        // then
        result
            .andExpect(status().isOk)
            .andExpect(jsonPath("$[0].detectionCount").value(12))

        verifyNoInteractions(towerService)
    }
}
