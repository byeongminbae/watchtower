// 실행 모드와 상관없이 크롤러 동작을 정하는 고정값

/** 페이지 하나를 여는(DOMContentLoaded 이벤트까지) 최대 시간. 넘기면 NAVIGATION_TIMEOUT 실패 결과로 돌려줌 */
export const NAVIGATION_TIMEOUT_MILLIS = 10_000;
export const PAGE_LOAD_WAIT_MILLIS = 3_000;
/**
 * load 이후 CSR 페이지가 데이터를 받아 그릴 때까지(networkidle) 기다리는 최대 시간. 넘기면 그때까지 그려진 화면의 텍스트를 수집함
 * 폴링이나 스트리밍처럼 요청이 끝나지 않는 페이지도 있어서, 탐색 제한 시간과 달리 넘겨도 실패로 보지 않음
 */
export const CLIENT_RENDERING_WAIT_MILLIS = 3_000;
/** 저장할 페이지 텍스트의 최대 크기(UTF-8 바이트). 넘기면 메모리와 저장소를 아끼기 위해 버리고 TEXT_TOO_LARGE 실패 결과로 돌려줌 */
export const MAX_TEXT_BYTES = 5 * 1024 * 1024;
/**
 * 페이지를 열기 시작해서 텍스트 추출과 스크린샷까지 마치는 최대 시간. 넘기면 브라우저를 닫고 PROCESSING_TIMEOUT 실패 결과로 돌려줌
 * 페이지 스크립트가 무한 루프로 렌더러를 붙잡으면 Playwright 의 evaluate 와 스크린샷이 끝나지 않아 크롤링 슬롯을 영원히 차지하기 때문
 * 탐색 제한 시간과 렌더링 대기 시간을 모두 쓰고도 처리할 여유가 남도록 잡음
 */
export const PROCESSING_TIMEOUT_MILLIS = 15_000;
/**
 * 받은 메시지를 다른 수신자에게 숨겨두는 시간. 이 안에 완료 처리하지 않으면 큐에 다시 나타나 다시 전달됨
 * 크롤링 도중 다시 나타나 중복 크롤링되지 않도록 처리 제한 시간보다 넉넉하게 잡음
 */
export const MESSAGE_VISIBILITY_SECONDS = 120;
/**
 * 큐가 비어 있을 때 receiveMessages() 가 메시지를 기다리는 최대 시간(롱 폴링). 그 안에 하나라도 들어오면 바로 응답하고, 끝까지 없으면 빈 배열을 돌려줌
 * 짧으면 빈 큐에 대한 요청 수(비용)가 늘고, 길면 크롤러 종료가 그만큼 늦어짐
 */
export const QUEUE_POLLING_TIMEOUT_SECONDS = 30;
/** 큐에서 메시지를 받거나 크롤링 결과를 저장, 발행하다가 실패했을 때 다음 메시지를 받기 전에 기다리는 시간. 장애 중에 요청과 오류 로그를 쉬지 않고 보내지 않기 위함 */
export const QUEUE_RETRY_DELAY_MILLIS = 60_000;
/** 페이지를 열 때 요청하지 않는 리소스 종류. 텍스트 수집과 스크린샷에 필요 없어서 받지 않고 메모리와 대역폭을 아낌 */
export const SKIPPED_RESOURCE_TYPES: ReadonlySet<string> = new Set(['media']);
export const MAX_SCREENSHOT_WIDTH_PIXELS = 1_920;
export const MAX_SCREENSHOT_HEIGHT_PIXELS = 10_000;
export const MAX_RECTS_PER_KEYWORD = 1_000;
