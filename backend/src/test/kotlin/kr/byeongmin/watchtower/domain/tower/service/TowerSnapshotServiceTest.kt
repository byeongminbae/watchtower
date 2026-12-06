package kr.byeongmin.watchtower.domain.tower.service

import kr.byeongmin.watchtower.domain.member.entity.Member
import kr.byeongmin.watchtower.domain.notification.entity.Notification
import kr.byeongmin.watchtower.domain.tower.accessor.TowerSnapshotAccessor
import kr.byeongmin.watchtower.domain.tower.client.SnapshotStorageClient
import kr.byeongmin.watchtower.domain.tower.client.TextDiffSummaryClient
import kr.byeongmin.watchtower.domain.tower.dto.CrawlResultMessageDto.PageContent
import kr.byeongmin.watchtower.domain.tower.dto.TowerCreateRequestDto
import kr.byeongmin.watchtower.domain.tower.entity.KeywordCondition
import kr.byeongmin.watchtower.domain.tower.entity.Tower
import kr.byeongmin.watchtower.domain.tower.entity.TowerRequestHistory
import kr.byeongmin.watchtower.domain.tower.entity.TowerSnapshot
import kr.byeongmin.watchtower.domain.tower.enums.PresenceChange
import kr.byeongmin.watchtower.domain.tower.sender.TowerNotificationSender
import kr.byeongmin.watchtower.domain.tower.vo.CssSelector
import kr.byeongmin.watchtower.domain.tower.vo.DetectionContent
import kr.byeongmin.watchtower.domain.tower.vo.HighlightableAreas
import kr.byeongmin.watchtower.domain.tower.vo.HighlightableAreasObjectName
import kr.byeongmin.watchtower.domain.tower.vo.ImageHash
import kr.byeongmin.watchtower.domain.tower.vo.Keyword
import kr.byeongmin.watchtower.domain.tower.vo.Screenshot
import kr.byeongmin.watchtower.domain.tower.vo.ScreenshotObjectName
import kr.byeongmin.watchtower.domain.tower.vo.TextDiff
import kr.byeongmin.watchtower.domain.tower.vo.TextHash
import kr.byeongmin.watchtower.domain.tower.vo.TextObjectName
import kr.byeongmin.watchtower.domain.tower.vo.TowerName
import kr.byeongmin.watchtower.domain.tower.vo.TowerUrl
import kr.byeongmin.watchtower.global.alert.AdminNotifier
import org.junit.jupiter.api.Test
import org.mockito.kotlin.any
import org.mockito.kotlin.argumentCaptor
import org.mockito.kotlin.doReturn
import org.mockito.kotlin.mock
import org.mockito.kotlin.never
import org.mockito.kotlin.spy
import org.mockito.kotlin.verify
import org.mockito.kotlin.verifyNoInteractions
import org.mockito.kotlin.whenever
import java.awt.Rectangle
import java.time.Duration
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertSame
import kotlin.test.assertTrue

class TowerSnapshotServiceTest {
    private val towerSnapshotAccessor = mock<TowerSnapshotAccessor>()
    private val towerNotificationSender = mock<TowerNotificationSender>()
    private val adminNotifier = mock<AdminNotifier>()
    private val textArea = Rectangle(0, 0, 300, 20)
    private val snapshotStorageClient = mock<SnapshotStorageClient> {
        on { getText(any()) } doReturn "본문"
        on { getHighlightableAreas(any()) } doReturn HighlightableAreas(
            textAreas = listOf(textArea),
            imageAreas = emptyList(),
            keywordAreas = emptyMap(),
        )
    }
    private val aiDiffSummary = "본문이 바뀌었어요"
    private val textDiffSummaryClient = mock<TextDiffSummaryClient> {
        on { summarize(any()) } doReturn aiDiffSummary
    }
    private val towerSnapshotService = TowerSnapshotService(
        towerSnapshotAccessor = towerSnapshotAccessor,
        towerNotificationSender = towerNotificationSender,
        snapshotStorageClient = snapshotStorageClient,
        textDiffSummaryClient = textDiffSummaryClient,
        adminNotifier = adminNotifier,
    )

    private val owner = mock<Member>()
    private val textHash = TextHash("a".repeat(64))
    private val textObjectName = TextObjectName("towers/7/2026-11-03T01:00:01.000Z.txt")
    private val dateTimeIgnoredTextHash = TextHash("d".repeat(64))
    private val previousTextHash = TextHash("b".repeat(64))
    private val previousTextObjectName = TextObjectName("towers/7/2026-11-02T01:00:01.000Z.txt")
    private val screenshotObjectName = ScreenshotObjectName("towers/7/2026-11-03T01:00:01.000Z.png")
    private val previousScreenshotObjectName = ScreenshotObjectName("towers/7/2026-11-02T01:00:01.000Z.png")
    private val highlightableAreasObjectName =
        HighlightableAreasObjectName("towers/7/2026-11-03T01:00:01.000Z-highlightable-areas.json")
    private val imageHash = ImageHash("c".repeat(64))
    private val towerCreateRequest = TowerCreateRequestDto(
        name = TowerName("타워"),
        url = TowerUrl.from("https://example.com"),
        fetchInterval = Duration.ofMinutes(10),
        includeInStat = true,
    )
    private val tower = spyTower(towerCreateRequest)
    private val requestHistory = mock<TowerRequestHistory> { on { tower } doReturn tower }

    private fun spyTower(towerCreateRequest: TowerCreateRequestDto): Tower {
        return spy(towerCreateRequest.to(owner)) {
            on { id } doReturn 7L
        }
    }

    private fun pageContent(
        textObjectName: TextObjectName? = this.textObjectName,
        imageHash: ImageHash? = null,
        detectionAreaSelector: CssSelector? = null,
        highlightableAreasObjectName: HighlightableAreasObjectName? = this.highlightableAreasObjectName,
    ): PageContent {
        return PageContent(
            textHash = textHash,
            dateTimeIgnoredTextHash = dateTimeIgnoredTextHash,
            detectionAreaSelector = detectionAreaSelector,
            textObjectName = textObjectName,
            screenshotObjectName = screenshotObjectName,
            highlightableAreasObjectName = highlightableAreasObjectName,
            imageHash = imageHash,
        )
    }

    private fun previousSnapshot(
        textHash: TextHash,
        textObjectName: TextObjectName,
        imageHash: ImageHash?,
        dateTimeIgnoredTextHash: TextHash = TextHash("e".repeat(64)),
        detectionAreaSelector: CssSelector? = null,
        screenshotObjectName: ScreenshotObjectName? = null,
    ): TowerSnapshot {
        return TowerSnapshot.of(
            towerRequestHistory = requestHistory,
            textObjectName = textObjectName,
            textHash = textHash,
            dateTimeIgnoredTextHash = dateTimeIgnoredTextHash,
            detectionAreaSelector = detectionAreaSelector,
            imageHash = imageHash,
            isChangeDetected = false,
            screenshotObjectName = screenshotObjectName,
        )
    }

    @Test
    fun `직전 버전이 없는 첫 페이지는 비교하지 않고 받은 그대로 변화를 감지하지 않은 버전으로 요청 이력과 연결해 저장함`() {
        // given
        whenever(towerSnapshotAccessor.findLatestSnapshot(7L)).thenReturn(null)

        // when
        towerSnapshotService.recordSnapshot(
            tower,
            requestHistory,
            pageContent(detectionAreaSelector = CssSelector(".stock")),
        )

        // then
        val savedSnapshot = argumentCaptor<TowerSnapshot>()
        verify(towerSnapshotAccessor).save(savedSnapshot.capture())
        assertFalse(savedSnapshot.firstValue.isChangeDetected)
        assertSame(requestHistory, savedSnapshot.firstValue.towerRequestHistory)
        assertEquals(textObjectName, savedSnapshot.firstValue.textObjectName)
        assertEquals(textHash, savedSnapshot.firstValue.textHash)
        assertEquals(dateTimeIgnoredTextHash, savedSnapshot.firstValue.dateTimeIgnoredTextHash)
        assertEquals(CssSelector(".stock"), savedSnapshot.firstValue.detectionAreaSelector)
        assertEquals(screenshotObjectName, savedSnapshot.firstValue.screenshotObjectName)
        verifyNoInteractions(snapshotStorageClient, towerNotificationSender)
        verify(tower, never()).detectsChange(any(), any())
    }

    @Test
    fun `직전 버전과 비교해 변화를 감지하면 변화를 감지한 버전으로 요청 이력과 연결해 저장함`() {
        // given
        val previousSnapshot = previousSnapshot(previousTextHash, previousTextObjectName, imageHash = null)
        whenever(towerSnapshotAccessor.findLatestSnapshot(7L)).thenReturn(previousSnapshot)
        doReturn(true).whenever(tower).detectsChange(any(), any())

        // when
        towerSnapshotService.recordSnapshot(tower, requestHistory, pageContent())

        // then
        val savedSnapshot = argumentCaptor<TowerSnapshot>()
        verify(towerSnapshotAccessor).save(savedSnapshot.capture())
        assertTrue(savedSnapshot.firstValue.isChangeDetected)
        assertSame(requestHistory, savedSnapshot.firstValue.towerRequestHistory)
        assertEquals(textObjectName, savedSnapshot.firstValue.textObjectName)
    }

    @Test
    fun `변화를 감지하면 변경 알림을 보내고 그 알림을 변화를 감지한 버전에 연결함`() {
        // given
        val previousSnapshot = previousSnapshot(previousTextHash, previousTextObjectName, imageHash = null)
        val notification = mock<Notification>()
        whenever(towerSnapshotAccessor.findLatestSnapshot(7L)).thenReturn(previousSnapshot)
        doReturn(true).whenever(tower).detectsChange(any(), any())
        whenever(towerNotificationSender.sendChangeDetected(tower, aiDiffSummary, false, null)).thenReturn(notification)

        // when
        towerSnapshotService.recordSnapshot(tower, requestHistory, pageContent())

        // then
        val savedSnapshot = argumentCaptor<TowerSnapshot>()
        verify(towerSnapshotAccessor).save(savedSnapshot.capture())
        assertSame(notification, savedSnapshot.firstValue.notification)
    }

    @Test
    fun `직전 버전과 달라도 감지 조건을 충족하지 않은 버전은 변경 알림을 보내지 않고 텍스트가 달라진 사실만 기록함`() {
        // given
        val previousSnapshot = previousSnapshot(previousTextHash, previousTextObjectName, imageHash = null)
        whenever(towerSnapshotAccessor.findLatestSnapshot(7L)).thenReturn(previousSnapshot)
        doReturn(false).whenever(tower).detectsChange(any(), any())

        // when
        towerSnapshotService.recordSnapshot(tower, requestHistory, pageContent())

        // then
        val savedSnapshot = argumentCaptor<TowerSnapshot>()
        verify(towerSnapshotAccessor).save(savedSnapshot.capture())
        assertNull(savedSnapshot.firstValue.notification)
        assertTrue(savedSnapshot.firstValue.hasDifferentText)
        verifyNoInteractions(towerNotificationSender)
    }

    @Test
    fun `변화를 감지하면 감지한 조건의 위치에서 직전 스크린샷과 달라진 곳을 표시한 스크린샷을 저장하고 새 버전과 변경 알림에 연결함`() {
        // given
        val previousSnapshot = previousSnapshot(
            previousTextHash,
            previousTextObjectName,
            imageHash = null,
            screenshotObjectName = previousScreenshotObjectName,
        )
        val highlightedScreenshotObjectName = ScreenshotObjectName("towers/7/2026-11-03T01:00:01.000Z-highlighted.png")
        val previousScreenshot = mock<Screenshot>()
        val highlightedScreenshot = mock<Screenshot>()
        val screenshot = mock<Screenshot> {
            on { toHighlightedChanges(previousScreenshot, listOf(textArea)) } doReturn highlightedScreenshot
        }
        whenever(towerSnapshotAccessor.findLatestSnapshot(7L)).thenReturn(previousSnapshot)
        doReturn(true).whenever(tower).detectsChange(any(), any())
        whenever(snapshotStorageClient.getScreenshot(previousScreenshotObjectName)).thenReturn(previousScreenshot)
        whenever(snapshotStorageClient.getScreenshot(screenshotObjectName)).thenReturn(screenshot)

        // when
        towerSnapshotService.recordSnapshot(tower, requestHistory, pageContent())

        // then
        val savedSnapshot = argumentCaptor<TowerSnapshot>()
        verify(snapshotStorageClient).saveScreenshot(highlightedScreenshotObjectName, highlightedScreenshot)
        verify(towerSnapshotAccessor).save(savedSnapshot.capture())
        assertEquals(screenshotObjectName, savedSnapshot.firstValue.screenshotObjectName)
        assertEquals(highlightedScreenshotObjectName, savedSnapshot.firstValue.highlightedScreenshotObjectName)
        verify(towerNotificationSender).sendChangeDetected(tower, aiDiffSummary, false, highlightedScreenshotObjectName)
    }

    @Test
    fun `감지한 조건에 현재 화면에서 칠할 위치가 없으면 스크린샷을 읽지 않고 표시 없이 새 버전을 저장함`() {
        // given
        val previousSnapshot = previousSnapshot(
            previousTextHash,
            previousTextObjectName,
            imageHash = null,
            screenshotObjectName = previousScreenshotObjectName,
        )
        whenever(towerSnapshotAccessor.findLatestSnapshot(7L)).thenReturn(previousSnapshot)
        doReturn(true).whenever(tower).detectsChange(any(), any())
        doReturn(emptyList<Rectangle>()).whenever(tower).findAreasToHighlight(any(), any(), any())

        // when
        towerSnapshotService.recordSnapshot(tower, requestHistory, pageContent())

        // then
        val savedSnapshot = argumentCaptor<TowerSnapshot>()
        verify(towerSnapshotAccessor).save(savedSnapshot.capture())
        assertNull(savedSnapshot.firstValue.highlightedScreenshotObjectName)
        verify(snapshotStorageClient, never()).getScreenshot(any())
    }

    @Test
    fun `크롤러가 칠할 수 있는 영역을 보내지 않은 결과는 변화를 감지해도 달라진 곳을 표시하지 않고 새 버전을 저장함`() {
        // given
        val previousSnapshot = previousSnapshot(
            previousTextHash,
            previousTextObjectName,
            imageHash = null,
            screenshotObjectName = previousScreenshotObjectName,
        )
        whenever(towerSnapshotAccessor.findLatestSnapshot(7L)).thenReturn(previousSnapshot)
        doReturn(true).whenever(tower).detectsChange(any(), any())

        // when
        towerSnapshotService.recordSnapshot(tower, requestHistory, pageContent(highlightableAreasObjectName = null))

        // then
        val savedSnapshot = argumentCaptor<TowerSnapshot>()
        verify(towerSnapshotAccessor).save(savedSnapshot.capture())
        assertNull(savedSnapshot.firstValue.highlightedScreenshotObjectName)
        verify(snapshotStorageClient, never()).getScreenshot(any())
    }

    @Test
    fun `직전 버전에 스크린샷이 없으면 변화를 감지해도 달라진 영역을 표시하지 않고 새 버전을 저장함`() {
        // given
        val previousSnapshot = previousSnapshot(previousTextHash, previousTextObjectName, imageHash = null)
        whenever(towerSnapshotAccessor.findLatestSnapshot(7L)).thenReturn(previousSnapshot)
        doReturn(true).whenever(tower).detectsChange(any(), any())

        // when
        towerSnapshotService.recordSnapshot(tower, requestHistory, pageContent())

        // then
        val savedSnapshot = argumentCaptor<TowerSnapshot>()
        verify(towerSnapshotAccessor).save(savedSnapshot.capture())
        assertNull(savedSnapshot.firstValue.highlightedScreenshotObjectName)
        verify(snapshotStorageClient, never()).getScreenshot(any())
    }

    @Test
    fun `변화를 감지하지 않은 버전은 스크린샷이 있어도 달라진 영역을 표시하지 않음`() {
        // given
        val previousSnapshot = previousSnapshot(
            previousTextHash,
            previousTextObjectName,
            imageHash = null,
            screenshotObjectName = previousScreenshotObjectName,
        )
        whenever(towerSnapshotAccessor.findLatestSnapshot(7L)).thenReturn(previousSnapshot)
        doReturn(false).whenever(tower).detectsChange(any(), any())

        // when
        towerSnapshotService.recordSnapshot(tower, requestHistory, pageContent())

        // then
        val savedSnapshot = argumentCaptor<TowerSnapshot>()
        verify(towerSnapshotAccessor).save(savedSnapshot.capture())
        assertNull(savedSnapshot.firstValue.highlightedScreenshotObjectName)
        verify(snapshotStorageClient, never()).getScreenshot(any())
    }

    @Test
    fun `달라진 영역을 표시한 스크린샷을 저장하지 못해도 표시 없이 새 버전을 저장하고 운영자에게 알림`() {
        // given
        val previousSnapshot = previousSnapshot(
            previousTextHash,
            previousTextObjectName,
            imageHash = null,
            screenshotObjectName = previousScreenshotObjectName,
        )
        whenever(towerSnapshotAccessor.findLatestSnapshot(7L)).thenReturn(previousSnapshot)
        doReturn(true).whenever(tower).detectsChange(any(), any())
        whenever(snapshotStorageClient.getScreenshot(any())).thenThrow(RuntimeException("외부 서비스 실패"))

        // when
        towerSnapshotService.recordSnapshot(tower, requestHistory, pageContent())

        // then
        val savedSnapshot = argumentCaptor<TowerSnapshot>()
        verify(towerSnapshotAccessor).save(savedSnapshot.capture())
        assertTrue(savedSnapshot.firstValue.isChangeDetected)
        assertNull(savedSnapshot.firstValue.highlightedScreenshotObjectName)
        verify(adminNotifier).sendErrorAlert(any(), any())
    }

    @Test
    fun `크롤러가 저장을 생략한 결과는 직전 버전과 달라도 새 버전을 저장하지 않음`() {
        // given
        val previousSnapshot = previousSnapshot(previousTextHash, previousTextObjectName, imageHash = null)
        whenever(towerSnapshotAccessor.findLatestSnapshot(7L)).thenReturn(previousSnapshot)

        // when
        towerSnapshotService.recordSnapshot(tower, requestHistory, pageContent(textObjectName = null))

        // then
        verify(towerSnapshotAccessor, never()).save(any())
        verifyNoInteractions(snapshotStorageClient)
        verify(tower, never()).detectsChange(any(), any())
    }

    @Test
    fun `날짜와 시간을 무시하는 타워는 원문 해시가 달라도 날짜와 시간을 뺀 해시가 같으면 새 버전 없이 크롤러가 올린 텍스트와 스크린샷을 지움`() {
        // given
        val previousSnapshot = previousSnapshot(
            previousTextHash,
            previousTextObjectName,
            imageHash = null,
            dateTimeIgnoredTextHash = dateTimeIgnoredTextHash,
        )
        val dateTimeIgnoringTower = spyTower(towerCreateRequest.copy(ignoreDateTime = true))
        whenever(towerSnapshotAccessor.findLatestSnapshot(7L)).thenReturn(previousSnapshot)

        // when
        towerSnapshotService.recordSnapshot(dateTimeIgnoringTower, requestHistory, pageContent())

        // then
        verify(towerSnapshotAccessor, never()).save(any())
        verify(snapshotStorageClient).deleteObject(textObjectName)
        verify(snapshotStorageClient).deleteObject(screenshotObjectName)
        verify(snapshotStorageClient, never()).getText(any())
    }

    @Test
    fun `날짜와 시간을 무시하지 않는 타워는 날짜와 시간을 뺀 해시가 같아도 원문 해시로 비교해 새 버전을 저장함`() {
        // given
        val previousSnapshot = previousSnapshot(
            previousTextHash,
            previousTextObjectName,
            imageHash = null,
            dateTimeIgnoredTextHash = dateTimeIgnoredTextHash,
        )
        whenever(towerSnapshotAccessor.findLatestSnapshot(7L)).thenReturn(previousSnapshot)

        // when
        towerSnapshotService.recordSnapshot(tower, requestHistory, pageContent())

        // then
        val previous = argumentCaptor<DetectionContent>()
        val current = argumentCaptor<DetectionContent>()
        verify(tower).detectsChange(previous.capture(), current.capture())
        assertEquals(previousTextHash, previous.firstValue.textHash)
        assertEquals(textHash, current.firstValue.textHash)
        verify(towerSnapshotAccessor).save(any())
    }

    @Test
    fun `감시 영역을 바꾼 뒤 첫 결과는 텍스트가 달라도 비교하지 않고 새 영역의 기준 버전으로 저장함`() {
        // given
        val previousSnapshot = previousSnapshot(
            previousTextHash,
            previousTextObjectName,
            imageHash = null,
            detectionAreaSelector = null,
        )
        whenever(towerSnapshotAccessor.findLatestSnapshot(7L)).thenReturn(previousSnapshot)

        // when
        towerSnapshotService.recordSnapshot(
            tower,
            requestHistory,
            pageContent(detectionAreaSelector = CssSelector(".stock")),
        )

        // then
        val savedSnapshot = argumentCaptor<TowerSnapshot>()
        verify(towerSnapshotAccessor).save(savedSnapshot.capture())
        assertFalse(savedSnapshot.firstValue.isChangeDetected)
        assertEquals(CssSelector(".stock"), savedSnapshot.firstValue.detectionAreaSelector)
    }

    @Test
    fun `텍스트가 같아도 감시 영역이 바뀌었으면 새 영역의 기준 버전을 저장함`() {
        // given
        val previousSnapshot = previousSnapshot(
            textHash,
            previousTextObjectName,
            imageHash = null,
            detectionAreaSelector = CssSelector(".price"),
        )
        whenever(towerSnapshotAccessor.findLatestSnapshot(7L)).thenReturn(previousSnapshot)

        // when
        towerSnapshotService.recordSnapshot(
            tower,
            requestHistory,
            pageContent(detectionAreaSelector = CssSelector(".stock")),
        )

        // then
        val savedSnapshot = argumentCaptor<TowerSnapshot>()
        verify(towerSnapshotAccessor).save(savedSnapshot.capture())
        assertEquals(CssSelector(".stock"), savedSnapshot.firstValue.detectionAreaSelector)
    }

    @Test
    fun `텍스트가 필요한 감지 조건이 없고 변화를 감지하지 않으면 버킷에서 텍스트를 읽지 않고 해시로만 판정함`() {
        // given
        val previousSnapshot = previousSnapshot(previousTextHash, previousTextObjectName, imageHash = null)
        val imageOnlyTower = spyTower(towerCreateRequest.copy(detectTextChange = false, detectImageChange = true))
        whenever(towerSnapshotAccessor.findLatestSnapshot(7L)).thenReturn(previousSnapshot)

        // when
        towerSnapshotService.recordSnapshot(imageOnlyTower, requestHistory, pageContent())

        // then
        val savedSnapshot = argumentCaptor<TowerSnapshot>()
        verify(towerSnapshotAccessor).save(savedSnapshot.capture())
        assertFalse(savedSnapshot.firstValue.isChangeDetected)
        verify(snapshotStorageClient, never()).getText(any())
    }

    @Test
    fun `텍스트가 바뀐 변화를 감지하면 두 버전 텍스트의 차이를 요약해 새 버전과 변경 알림에 담음`() {
        // given
        val previousSnapshot = previousSnapshot(previousTextHash, previousTextObjectName, imageHash = null)
        whenever(towerSnapshotAccessor.findLatestSnapshot(7L)).thenReturn(previousSnapshot)
        whenever(snapshotStorageClient.getText(previousTextObjectName)).thenReturn("가격 12,000원\n")
        whenever(snapshotStorageClient.getText(textObjectName)).thenReturn("가격 9,900원\n")

        // when
        towerSnapshotService.recordSnapshot(tower, requestHistory, pageContent())

        // then
        val summarizedTextDiff = argumentCaptor<TextDiff>()
        val savedSnapshot = argumentCaptor<TowerSnapshot>()
        verify(textDiffSummaryClient).summarize(summarizedTextDiff.capture())
        verify(towerSnapshotAccessor).save(savedSnapshot.capture())
        assertEquals(
            TextDiff.of("가격 12,000원\n", "가격 9,900원\n").gitStyleDiff,
            summarizedTextDiff.firstValue.gitStyleDiff,
        )
        assertEquals(aiDiffSummary, savedSnapshot.firstValue.aiDiffSummary)
        assertTrue(savedSnapshot.firstValue.hasDifferentText)
        verify(towerNotificationSender).sendChangeDetected(tower, aiDiffSummary, false, null)
    }

    @Test
    fun `텍스트는 그대로고 이미지만 바뀐 변화는 텍스트를 읽지 않고 AI 요약 없이 이미지 변화로 기록하고 알림`() {
        // given
        val previousSnapshot = previousSnapshot(textHash, previousTextObjectName, imageHash = ImageHash("f".repeat(64)))
        whenever(towerSnapshotAccessor.findLatestSnapshot(7L)).thenReturn(previousSnapshot)
        doReturn(true).whenever(tower).detectsChange(any(), any())

        // when
        towerSnapshotService.recordSnapshot(tower, requestHistory, pageContent(imageHash = imageHash))

        // then
        val savedSnapshot = argumentCaptor<TowerSnapshot>()
        verify(towerSnapshotAccessor).save(savedSnapshot.capture())
        assertNull(savedSnapshot.firstValue.aiDiffSummary)
        assertFalse(savedSnapshot.firstValue.hasDifferentText)
        assertTrue(savedSnapshot.firstValue.hasDifferentImage)
        verify(towerNotificationSender).sendChangeDetected(tower, null, true, null)
        verify(snapshotStorageClient, never()).getText(any())
        verifyNoInteractions(textDiffSummaryClient)
    }

    @Test
    fun `이미지 변화만 감지하는 타워는 텍스트도 바뀌었어도 AI 요약 없이 이미지 변화로 알림`() {
        // given
        val previousSnapshot = previousSnapshot(
            previousTextHash,
            previousTextObjectName,
            imageHash = ImageHash("f".repeat(64)),
        )
        val imageOnlyTower = spyTower(towerCreateRequest.copy(detectTextChange = false, detectImageChange = true))
        whenever(towerSnapshotAccessor.findLatestSnapshot(7L)).thenReturn(previousSnapshot)

        // when
        towerSnapshotService.recordSnapshot(imageOnlyTower, requestHistory, pageContent(imageHash = imageHash))

        // then
        val savedSnapshot = argumentCaptor<TowerSnapshot>()
        verify(towerSnapshotAccessor).save(savedSnapshot.capture())
        assertNull(savedSnapshot.firstValue.aiDiffSummary)
        assertTrue(savedSnapshot.firstValue.hasDifferentText)
        assertTrue(savedSnapshot.firstValue.hasDifferentImage)
        verify(towerNotificationSender).sendChangeDetected(imageOnlyTower, null, true, null)
        verifyNoInteractions(textDiffSummaryClient)
    }

    @Test
    fun `키워드와 이미지를 감지하는 타워는 키워드가 없는 텍스트와 이미지가 함께 바뀌면 AI 요약 없이 이미지 변화로 알림`() {
        // given
        val previousSnapshot = previousSnapshot(
            previousTextHash,
            previousTextObjectName,
            imageHash = ImageHash("f".repeat(64)),
        )
        val keywordImageTower = spyTower(towerCreateRequest.copy(detectTextChange = false, detectImageChange = true))
        KeywordCondition.from(keywordImageTower, Keyword("재입고"), PresenceChange.APPEAR)
        whenever(towerSnapshotAccessor.findLatestSnapshot(7L)).thenReturn(previousSnapshot)
        whenever(snapshotStorageClient.getText(previousTextObjectName)).thenReturn("조회수 1\n")
        whenever(snapshotStorageClient.getText(textObjectName)).thenReturn("조회수 2\n")

        // when
        towerSnapshotService.recordSnapshot(keywordImageTower, requestHistory, pageContent(imageHash = imageHash))

        // then
        verify(towerNotificationSender).sendChangeDetected(keywordImageTower, null, true, null)
        verifyNoInteractions(textDiffSummaryClient, adminNotifier)
    }

    @Test
    fun `요약을 만들지 못하면 요약 없이 새 버전을 저장하고 변경 알림을 보낸 뒤 운영자에게 알림`() {
        // given
        val previousSnapshot = previousSnapshot(previousTextHash, previousTextObjectName, imageHash = null)
        whenever(towerSnapshotAccessor.findLatestSnapshot(7L)).thenReturn(previousSnapshot)
        whenever(textDiffSummaryClient.summarize(any())).thenThrow(RuntimeException("외부 서비스 실패"))

        // when
        towerSnapshotService.recordSnapshot(tower, requestHistory, pageContent())

        // then
        val savedSnapshot = argumentCaptor<TowerSnapshot>()
        verify(towerSnapshotAccessor).save(savedSnapshot.capture())
        assertTrue(savedSnapshot.firstValue.isChangeDetected)
        assertNull(savedSnapshot.firstValue.aiDiffSummary)
        verify(towerNotificationSender).sendChangeDetected(tower, null, false, null)
        verify(adminNotifier).sendErrorAlert(any(), any())
    }

    @Test
    fun `키워드 조건이 있으면 직전 버전과 이번 버전의 텍스트를 버킷에서 읽어 판정함`() {
        // given
        val previousSnapshot = previousSnapshot(previousTextHash, previousTextObjectName, imageHash = null)
        val keywordOnlyTower = spyTower(towerCreateRequest.copy(detectTextChange = false))
        KeywordCondition.from(keywordOnlyTower, Keyword("재입고"), PresenceChange.APPEAR)
        whenever(towerSnapshotAccessor.findLatestSnapshot(7L)).thenReturn(previousSnapshot)
        whenever(snapshotStorageClient.getText(previousTextObjectName)).thenReturn("품절")
        whenever(snapshotStorageClient.getText(textObjectName)).thenReturn("재입고")

        // when
        towerSnapshotService.recordSnapshot(keywordOnlyTower, requestHistory, pageContent())

        // then
        val savedSnapshot = argumentCaptor<TowerSnapshot>()
        verify(towerSnapshotAccessor).save(savedSnapshot.capture())
        assertTrue(savedSnapshot.firstValue.isChangeDetected)
        verify(snapshotStorageClient).getText(previousTextObjectName)
        verify(snapshotStorageClient).getText(textObjectName)
    }

    @Test
    fun `텍스트는 같고 이미지만 바뀌면 직전 버전의 텍스트 객체가 아닌 크롤러가 새로 저장한 객체를 가리키는 새 버전을 저장함`() {
        // given
        val previousSnapshot = previousSnapshot(textHash, previousTextObjectName, imageHash = ImageHash("f".repeat(64)))
        whenever(towerSnapshotAccessor.findLatestSnapshot(7L)).thenReturn(previousSnapshot)

        // when
        towerSnapshotService.recordSnapshot(tower, requestHistory, pageContent(imageHash = imageHash))

        // then
        val savedSnapshot = argumentCaptor<TowerSnapshot>()
        verify(towerSnapshotAccessor).save(savedSnapshot.capture())
        assertEquals(textObjectName, savedSnapshot.firstValue.textObjectName)
        assertEquals(imageHash, savedSnapshot.firstValue.imageHash)
    }

    @Test
    fun `키워드 조건 판정에 필요한 텍스트를 버킷에서 읽지 못하면 새 버전을 저장하지 않고 실패를 그대로 던짐`() {
        // given
        val previousSnapshot = previousSnapshot(previousTextHash, previousTextObjectName, imageHash = null)
        val keywordOnlyTower = spyTower(towerCreateRequest.copy(detectTextChange = false))
        KeywordCondition.from(keywordOnlyTower, Keyword("재입고"), PresenceChange.APPEAR)
        whenever(towerSnapshotAccessor.findLatestSnapshot(7L)).thenReturn(previousSnapshot)
        whenever(snapshotStorageClient.getText(any())).thenThrow(RuntimeException("외부 서비스 실패"))

        // when & then
        assertFailsWith<RuntimeException> {
            towerSnapshotService.recordSnapshot(keywordOnlyTower, requestHistory, pageContent())
        }
        verify(towerSnapshotAccessor, never()).save(any())
    }
}
