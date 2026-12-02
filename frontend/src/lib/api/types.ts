import { ApiError } from "./errors";

export type ApiDataGuard<T> = (value: unknown) => value is T;

export function invalidResponse(status: number): ApiError {
  return new ApiError("서버 응답 형식이 올바르지 않아요.", status);
}
