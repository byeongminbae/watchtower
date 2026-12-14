export class ResultDeliveryError extends Error {
  constructor(cause: unknown) {
    super('크롤링 결과 저장 또는 발행 실패', { cause });
  }
}
