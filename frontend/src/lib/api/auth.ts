import { apiClient } from "./client";
import type { SessionPrincipal } from "@/lib/session";

export const DISCORD_LOGIN_PATH = "/bff/oauth2/authorization/discord";

export const authApi = {
  getSession: () => apiClient.get<SessionPrincipal>("/bff/auth/session"),
  logout: () => apiClient.deleteEmpty("/bff/auth/logout"),
};
