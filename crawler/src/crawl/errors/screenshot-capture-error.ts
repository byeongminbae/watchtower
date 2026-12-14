export class ScreenshotCaptureError extends Error {
  constructor(cause: unknown) {
    super('스크린샷 캡처 실패', { cause });
  }
}
