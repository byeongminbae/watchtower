export class ApiError extends Error {
  readonly name: string = "ApiError";

  constructor(
    message: string,
    readonly status: number,
  ) {
    super(message);
  }
}
