import { apiClient } from "./client";
import type { Member } from "@/types/member";

export const memberApi = {
  getMember: (memberId: number) => apiClient.get<Member>(`/bff/member/${String(memberId)}`),

  updateMember: (memberId: number, body: Pick<Member, "nickname" | "profileImageUrl">) =>
    apiClient.put<Member>(`/bff/member/${String(memberId)}`, body),

  deleteMember: (memberId: number) => apiClient.deleteEmpty(`/bff/member/${String(memberId)}`),

  sendTestNotification: (memberId: number) => apiClient.postEmpty(`/bff/member/${String(memberId)}/test-notification`),
};
