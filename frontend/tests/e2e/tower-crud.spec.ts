import { expect, test } from "../fixtures";

test("소멸 조건으로 타워를 등록하고 수정과 삭제를 완료할 것이다", async ({ page, login, request }) => {
  // given
  const session = await login();
  await page.goto("/towers");
  await page.getByRole("button", { name: "타워 등록" }).click();
  const dialog = page.getByRole("dialog");
  await dialog.getByLabel("사이트 이름").fill("새 타워");
  await dialog.getByLabel("감시할 URL").fill("https://example.com/new");
  await dialog.getByRole("switch", { name: "이미지 변화" }).click();
  await dialog.getByRole("textbox", { name: "감시할 영역 (선택)" }).fill(".job-list");
  await dialog.getByRole("radio", { name: /키워드만/ }).click();
  await expect(dialog.getByRole("radio", { name: /모든 변화/ })).not.toBeChecked();
  await dialog.getByRole("button", { name: "사라질 때", exact: true }).click();
  await dialog.getByRole("textbox", { name: "키워드" }).fill("모집 마감");
  await dialog.getByLabel("확인 주기 (분)").fill("10");
  // when
  await dialog.getByRole("button", { name: "등록", exact: true }).click();
  // then
  await expect(page.getByRole("heading", { name: "새 타워", exact: true })).toBeVisible();
  await expect(page.getByText("키워드 1개", { exact: true })).toBeVisible();
  await expect(page.getByText("이미지 변화 감지", { exact: true })).toBeVisible();
  await expect(page.getByText("영역: .job-list", { exact: true })).toBeVisible();
  await expect(page.getByText("페이지를 확인하고 있어요", { exact: true })).toBeVisible();
  const records: unknown = await (await request.get(`http://127.0.0.1:4100/__test/records?session=${session}`)).json();
  expect(records).toContainEqual(
    expect.objectContaining({
      method: "POST",
      path: "/api/v1/towers",
      csrf: "csrf-fixture",
      body: {
        name: "새 타워",
        url: "https://example.com/new",
        fetchInterval: "PT10M",
        includeInStat: true,
        detectTextChange: false,
        detectImageChange: true,
        ignoreDateTime: false,
        detectionAreaSelector: ".job-list",
        conditions: [{ type: "KEYWORD", keyword: "모집 마감", satisfiedWhen: "DISAPPEAR" }],
      },
    }),
  );
  // when
  await page.getByRole("button", { name: "타워 수정" }).click();
  await dialog.getByLabel("사이트 이름").fill("수정 타워");
  await expect(dialog.getByRole("list", { name: "추가한 키워드" })).toContainText("모집 마감사라질 때");
  await dialog.getByRole("textbox", { name: "키워드" }).fill("다시 모집");
  await dialog.getByRole("button", { name: "키워드 추가", exact: true }).click();
  await dialog.getByRole("button", { name: "저장", exact: true }).click();
  // then
  await expect(page.getByRole("heading", { name: "수정 타워", exact: true })).toBeVisible();
  await expect(page.getByText("키워드 2개", { exact: true })).toBeVisible();
  // when
  await page.getByRole("button", { name: "타워 삭제", exact: true }).click();
  await page.getByRole("alertdialog").getByRole("button", { name: "삭제", exact: true }).click();
  // then
  await expect(page.getByRole("heading", { name: "수정 타워", exact: true })).toHaveCount(0);
});

test("키워드만 감지하던 타워를 모든 텍스트 변화로 바꾸면 키워드가 삭제된다고 알리고 조건을 비울 것이다", async ({
  page,
  login,
}) => {
  // given
  await login();
  await page.goto("/towers/9");
  await page.getByRole("button", { name: "타워 수정" }).click();
  const dialog = page.getByRole("dialog");
  await expect(dialog.getByRole("radio", { name: /키워드만/ })).toBeChecked();
  // when
  await dialog.getByRole("radio", { name: /모든 변화/ }).click();
  // then
  await expect(dialog.getByText("저장하면 등록한 키워드 1개가 삭제돼요.", { exact: true })).toBeVisible();
  // when
  await dialog.getByRole("button", { name: "저장", exact: true }).click();
  // then
  await expect(page.getByText("텍스트 변화 감지", { exact: true })).toBeVisible();
  await expect(page.getByText("키워드 1개", { exact: true })).toHaveCount(0);
});

test("키워드를 많이 추가해도 타워 수정 창의 높이는 그대로이고 키워드 영역 안에서 스크롤될 것이다", async ({
  page,
  login,
}) => {
  // given
  await login();
  await page.goto("/towers/9");
  await page.getByRole("button", { name: "타워 수정" }).click();
  const form = page.getByRole("dialog").locator("form");
  const keywords = form.getByRole("list", { name: "추가한 키워드" });
  await expect(keywords.getByRole("listitem")).toHaveCount(1);
  const heightBefore = await form.evaluate((element) => element.scrollHeight);
  // when
  for (let count = 1; count <= 12; count++) {
    await form.getByRole("textbox", { name: "키워드" }).fill(`늘어나는 키워드 ${String(count)}`);
    await page.keyboard.press("Enter");
  }
  // then
  await expect(keywords.getByRole("listitem")).toHaveCount(13);
  expect(await form.evaluate((element) => element.scrollHeight)).toBe(heightBefore);
  expect(await keywords.evaluate((element) => element.scrollHeight > element.clientHeight)).toBe(true);
});

test("텍스트 변화를 끄면 저장할 수 없다고 알리고 이미지 변화를 켜면 다시 등록할 수 있을 것이다", async ({
  page,
  login,
}) => {
  // given
  await login();
  await page.goto("/towers");
  await page.getByRole("button", { name: "타워 등록" }).click();
  const dialog = page.getByRole("dialog");
  await dialog.getByLabel("사이트 이름").fill("이미지 타워");
  await dialog.getByLabel("감시할 URL").fill("https://example.com/image");
  // when
  await dialog.getByRole("switch", { name: /텍스트 변화/ }).click();
  // then
  await expect(dialog.getByText("텍스트나 이미지 변화 중 하나 이상을 켜 주세요.", { exact: true })).toBeVisible();
  await expect(dialog.getByRole("button", { name: "등록", exact: true })).toBeDisabled();
  // when
  await dialog.getByRole("switch", { name: "이미지 변화" }).click();
  // then
  await expect(dialog.getByRole("radio")).toHaveCount(0);
  await expect(dialog.getByRole("button", { name: "등록", exact: true })).toBeEnabled();
});

test("크롤링에 실패한 타워를 다시 확인하면 확인 중으로 바뀌고 재시도를 요청할 것이다", async ({
  page,
  login,
  request,
}) => {
  // given
  const session = await login();
  await request.get(`http://127.0.0.1:4100/__test/fail-crawl?session=${session}&towerId=9`);
  await page.goto("/towers/9");
  await expect(page.getByText("페이지를 확인하지 못했어요", { exact: true })).toBeVisible();
  // when
  await page.getByRole("button", { name: "다시 확인", exact: true }).click();
  // then
  await expect(page.getByText("페이지를 확인하고 있어요", { exact: true })).toBeVisible();
  await expect(page.getByText("페이지를 확인하지 못했어요", { exact: true })).toHaveCount(0);
  const records: unknown = await (await request.get(`http://127.0.0.1:4100/__test/records?session=${session}`)).json();
  expect(records).toContainEqual(
    expect.objectContaining({ method: "POST", path: "/api/v1/towers/9/crawl-retry", csrf: "csrf-fixture" }),
  );
});

test("변화 기록 히트맵은 처음에 가장 최근 변화가 감지된 시간대를 골라 그 시간의 기록만 보여줄 것이다", async ({
  page,
  login,
}) => {
  // given
  await login();
  // when
  await page.goto("/towers/9");
  // then
  await expect(page.getByRole("button", { name: /변화 1건$/, pressed: true })).toBeVisible();
  await expect(page.getByRole("button", { name: /신규 채용 공고/ })).toBeVisible();
  await expect(page.getByRole("button", { name: /마감된 공고 정리/ })).toHaveCount(0);
});

test("변화 기록 히트맵에서 다른 시간대 칸을 누르면 그 시간의 기록으로 바꿔 보여줄 것이다", async ({ page, login }) => {
  // given
  await login();
  await page.goto("/towers/9");
  // when
  await page.getByRole("button", { name: /변화 1건$/, pressed: false }).click();
  // then
  await expect(page.getByRole("button", { name: /마감된 공고 정리/ })).toBeVisible();
  await expect(page.getByRole("button", { name: /신규 채용 공고/ })).toHaveCount(0);
});

test("모바일 화면에서는 변화 기록 히트맵 칸을 3시간 단위로 묶어 누르기 쉽게 보여줄 것이다", async ({ page, login }) => {
  // given
  await page.setViewportSize({ width: 390, height: 844 });
  await login();
  // when
  await page.goto("/towers/9");
  // then
  const selectedSlot = page.getByRole("button", { name: /\d+~\d+시 변화 1건$/, pressed: true });
  await expect(selectedSlot).toBeVisible();
  const selectedSlotBox = await selectedSlot.boundingBox();
  expect(selectedSlotBox?.width).toBeGreaterThanOrEqual(24);
  expect(selectedSlotBox?.height).toBeGreaterThanOrEqual(24);
});

test("변화 기록 오른쪽에 변경 부분 스크린샷을 작게 보여줄 것이다", async ({ page, login }) => {
  // given
  await login();
  // when
  await page.goto("/towers/9");
  // then
  await expect(page.getByRole("button", { name: /신규 채용 공고/ }).locator("img")).toHaveAttribute(
    "src",
    "/bff/towers/9/snapshots/1/screenshot",
  );
});

test("변화 기록을 누르면 창에서 감지 시간과 알림 시간과 AI 요약을 스크린샷과 나눠 보여줄 것이다", async ({
  page,
  login,
}) => {
  // given
  await login();
  await page.goto("/towers/9");
  // when
  await page.getByRole("button", { name: /신규 채용 공고/ }).click();
  // then
  const dialog = page.getByRole("dialog", { name: "변화 상세" });
  await expect(dialog.getByRole("term")).toHaveText(["감지 시간", "알림 시간"]);
  await expect(dialog.getByRole("definition")).toHaveText([/^\d+월 \d+일 \d{2}:\d{2}$/, /^\d+월 \d+일 \d{2}:\d{2}$/]);
  const aiSummary = dialog.getByRole("alert");
  await expect(aiSummary.getByText("AI 요약", { exact: true })).toBeVisible();
  await expect(aiSummary.getByText("신규 채용 공고", { exact: true })).toBeVisible();
});

test("알림을 보내지 않은 변화 기록을 누르면 창에서 알림을 보내지 않았다고 보여줄 것이다", async ({ page, login }) => {
  // given
  await login();
  await page.goto("/towers/9");
  await page.getByRole("button", { name: /변화 1건$/, pressed: false }).click();
  // when
  await page.getByRole("button", { name: /마감된 공고 정리/ }).click();
  // then
  await expect(page.getByRole("dialog", { name: "변화 상세" }).getByRole("definition").last()).toHaveText(
    "보내지 않았어요",
  );
});

test("변화 기록을 누르면 다른 화면으로 이동하지 않고 창에서 변경 부분 스크린샷을 크게 보여줄 것이다", async ({
  page,
  login,
}) => {
  // given
  await login();
  await page.goto("/towers/9");
  // when
  await page.getByRole("button", { name: /신규 채용 공고/ }).click();
  // then
  const dialog = page.getByRole("dialog", { name: "변화 상세" });
  await expect(dialog.getByRole("img", { name: "새로 생기거나 바뀐 곳을 표시한 스크린샷 원본" })).toHaveJSProperty(
    "complete",
    true,
  );
  await expect(page).toHaveURL(/\/towers\/9$/);
  expect(page.context().pages()).toHaveLength(1);
  const { clientHeight, scrollHeight } = await dialog.evaluate((content) => ({
    clientHeight: content.clientHeight,
    scrollHeight: content.scrollHeight,
  }));
  expect(scrollHeight).toBeGreaterThan(clientHeight);
});

for (const { viewport, isSideBySide } of [
  { viewport: { width: 1280, height: 800 }, isSideBySide: true },
  { viewport: { width: 390, height: 844 }, isSideBySide: false },
]) {
  test(`너비가 ${String(viewport.width)}px 인 화면에서는 사라진 곳과 바뀐 곳의 스크린샷을 ${isSideBySide ? "좌우로" : "위아래로"} 보여줄 것이다`, async ({
    page,
    login,
  }) => {
    // given
    await page.setViewportSize(viewport);
    await login();
    await page.goto("/towers/9");
    // when
    await page.getByRole("button", { name: /신규 채용 공고/ }).click();
    // then
    const dialog = page.getByRole("dialog", { name: "변화 상세" });
    const [disappeared, changed] = await dialog
      .getByRole("figure")
      .evaluateAll((figures) => figures.map((figure) => figure.getBoundingClientRect().toJSON() as DOMRect));
    expect(disappeared?.y === changed?.y).toBe(isSideBySide);
    expect(disappeared?.x === changed?.x).toBe(!isSideBySide);
  });
}
