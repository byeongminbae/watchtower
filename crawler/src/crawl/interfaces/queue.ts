export interface ReceivedMessage {
  readonly content: string;
  readonly receipt: string;
  readonly deliveryCount: number;
}

export abstract class RequestQueue {
  /** 메시지가 없으면 최대 폴링 대기 시간만큼 기다린 뒤 빈 배열을 돌려줌 */
  abstract receiveMessages(limit: number): Promise<ReceivedMessage[]>;

  /** 지우지 못한 메시지는 visibility 시간이 지나면 다시 전달됨 */
  abstract deleteMessages(receipts: readonly string[]): Promise<void>;
}

export abstract class ResultQueue<T> {
  /** 전부 넣거나 전부 실패함 */
  abstract sendMessages(messages: readonly T[]): Promise<void>;
}
