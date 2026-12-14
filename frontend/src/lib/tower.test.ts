import { describe, expect, it } from "vitest";
import {
  describeCrawlFailure,
  EMPTY_CONDITION,
  isDetectionAreaSelectorValid,
  isDetectionValid,
  textDetectionOf,
  toDetectionRequest,
} from "./tower";
import type { CrawlerResultCode, TowerConditionInput, TowerDetectionInput } from "@/types/tower";

describe("감시 영역 선택자 검사", () => {
  it("쉼표로 묶은 여러 선택자는 크롤러가 찾을 수 있으므로 올바른 값으로 볼 것이다", () => {
    // given
    const selector = ".price, #stock > li";
    // when
    const result = isDetectionAreaSelectorValid(selector);
    // then
    expect(result).toBe(true);
  });

  it("문법이 틀린 선택자는 크롤러가 실패하므로 저장 전에 거부할 것이다", () => {
    // given
    const selector = ".price,";
    // when
    const result = isDetectionAreaSelectorValid(selector);
    // then
    expect(result).toBe(false);
  });

  it("비워 둔 영역은 페이지 전체를 감시하므로 올바른 값으로 볼 것이다", () => {
    // when
    const result = isDetectionAreaSelectorValid(null);
    // then
    expect(result).toBe(true);
  });
});

describe("크롤링 실패 안내", () => {
  it("글자가 너무 많아 실패하면 감시할 영역으로 범위를 줄이라고 안내할 것이다", () => {
    // when
    const result = describeCrawlFailure("TEXT_TOO_LARGE");
    // then
    expect(result).toBe("확인할 글자가 너무 많아요. 타워 수정에서 감시할 영역을 지정해 범위를 줄여 주세요.");
  });

  it("화면이 아직 모르는 결과 코드가 오면 기본 실패 안내를 보여줄 것이다", () => {
    // given
    const newResultCode = "NEW_RESULT_CODE" as CrawlerResultCode;
    // when
    const result = describeCrawlFailure(newResultCode);
    // then
    expect(result).toBe(describeCrawlFailure("UNKNOWN"));
  });

  it("크롤링 결과가 없으면 결과를 받지 못했다고 안내할 것이다", () => {
    // when
    const result = describeCrawlFailure(null);
    // then
    expect(result).toBe("확인 결과를 받지 못했어요. 잠시 뒤 다시 확인해 주세요.");
  });
});

describe("텍스트 감지 방식", () => {
  const keyword: TowerConditionInput = { type: "KEYWORD", keyword: "재입고", satisfiedWhen: "APPEAR" };
  const detection: TowerDetectionInput = {
    textDetection: "KEYWORD",
    detectImageChange: false,
    ignoreDateTime: false,
    detectionAreaSelector: null,
    conditions: [],
    pendingCondition: EMPTY_CONDITION,
  };

  it("이미지 변화만 감지하는 타워는 텍스트를 감지하지 않는다고 볼 것이다", () => {
    // when
    const result = textDetectionOf({ ...detection, detectTextChange: false, detectImageChange: true }, 0);
    // then
    expect(result).toBe("NONE");
  });

  it("키워드 조건이 있으면 텍스트 변화 감지가 켜져 있어도 키워드만 감지한다고 볼 것이다", () => {
    // when
    const result = textDetectionOf({ ...detection, detectTextChange: true }, 1);
    // then
    expect(result).toBe("KEYWORD");
  });

  it.each([
    ["ALL", true, []],
    ["KEYWORD", false, [keyword]],
    ["NONE", false, []],
  ] as const)(
    "%s 를 고르면 텍스트 변화 감지를 %s 로 보내고 키워드만 감지할 때만 키워드를 보낼 것이다",
    (textDetection, detectTextChange, conditions) => {
      // when
      const result = toDetectionRequest({ ...detection, textDetection, conditions: [keyword] });
      // then
      expect(result).toEqual({
        detectTextChange,
        detectImageChange: false,
        ignoreDateTime: false,
        detectionAreaSelector: null,
        conditions,
      });
    },
  );

  it("추가를 누르지 않고 입력칸에 남은 키워드도 함께 보낼 것이다", () => {
    // when
    const result = toDetectionRequest({
      ...detection,
      conditions: [keyword],
      pendingCondition: { ...keyword, keyword: "품절" },
    });
    // then
    expect(result.conditions).toEqual([keyword, { ...keyword, keyword: "품절" }]);
  });

  it("텍스트와 이미지를 모두 감지하지 않거나 키워드만 감지하는데 키워드가 없으면 저장할 수 없다고 볼 것이다", () => {
    // when
    const results = [isDetectionValid({ ...detection, textDetection: "NONE" }), isDetectionValid(detection)];
    // then
    expect(results).toEqual([false, false]);
  });
});
