export interface ReceivedMessage {
  readonly content: string;
  readonly receipt: string;
  readonly deliveryCount: number;
}

export interface RequestQueue {
  /** 메시지가 없으면 최대 폴링 대기 시간만큼 기다린 뒤 빈 배열을 돌려줌 */
  receive(limit: number): Promise<ReceivedMessage[]>;

  /** 지우지 못한 메시지는 visibility 시간이 지나면 다시 전달됨 */
  completeAll(receipts: readonly string[]): Promise<void>;
}

export interface ResultQueue {
  /** 전부 넣거나 전부 실패함 */
  publishAll(contents: readonly string[]): Promise<void>;
}
