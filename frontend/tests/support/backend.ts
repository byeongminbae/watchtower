import { createServer, type IncomingMessage, type ServerResponse } from "node:http";
import type { Member } from "@/types/member";
import type { Tower, TowerCondition } from "@/types/tower";
import type { AdminMember } from "@/types/admin";

interface State {
  member: Member;
  towers: Tower[];
  conditions: Map<number, TowerCondition[]>;
  members: AdminMember[];
  records: { method: string; path: string; body: unknown; csrf: string | undefined }[];
}
const timestamp = "2026-10-26T12:00:00";
const frontendUrl = "http://127.0.0.1:3000";
const states = new Map<string, State>();
const oauthStates = new Map<string, string>();
const invalidSessions = new Set<string>();
let sequence = 100;
function makeState(): State {
  const member = { id: 7, nickname: "테스트 회원", profileImageUrl: "/watchtower-icon.png", lastSignInAt: timestamp };
  const tower: Tower = {
    id: 9,
    name: "채용 공고",
    url: "https://example.com/jobs",
    fetchInterval: "PT5M",
    includeInStat: true,
    detectTextChange: false,
    detectImageChange: false,
    ignoreDateTime: false,
    detectionAreaSelector: null,
    status: "READY",
    faviconUrl: "/watchtower-icon.png",
    lastFetchedAt: timestamp,
    lastCrawlerResultCode: "FETCHED",
    lastNotifiedAt: timestamp,
    latestAiSummary: "새 공고가 등록되었어요.",
  };
  return {
    member,
    towers: [tower],
    conditions: new Map([[9, [{ id: 1, type: "KEYWORD", keyword: "채용", satisfiedWhen: "APPEAR" }]]]),
    records: [],
    members: [
      { ...member, role: "NORMAL", bannedAt: null, banReason: null, deletedAt: null },
      {
        ...member,
        id: 8,
        nickname: "정지 회원",
        role: "NORMAL",
        bannedAt: timestamp,
        banReason: "정책 위반",
        deletedAt: null,
      },
      {
        ...member,
        id: 10,
        nickname: "탈퇴 회원",
        role: "NORMAL",
        bannedAt: null,
        banReason: null,
        deletedAt: timestamp,
      },
    ],
  };
}
function record(value: unknown): value is Record<string, unknown> {
  return typeof value === "object" && value !== null && !Array.isArray(value);
}
function conditionsOf(items: unknown[]): TowerCondition[] {
  return items.flatMap((item) => {
    if (typeof item !== "object" || item === null || !("keyword" in item) || !("satisfiedWhen" in item)) return [];
    const { keyword, satisfiedWhen } = item;
    const isKeywordCondition =
      "type" in item &&
      item.type === "KEYWORD" &&
      typeof keyword === "string" &&
      (satisfiedWhen === "APPEAR" || satisfiedWhen === "DISAPPEAR");
    return isKeywordCondition ? [{ id: ++sequence, type: "KEYWORD", keyword, satisfiedWhen }] : [];
  });
}
function detection(
  body: Record<string, unknown>,
): Pick<Tower, "detectTextChange" | "detectImageChange" | "ignoreDateTime" | "detectionAreaSelector"> | null {
  if (
    typeof body.detectTextChange !== "boolean" ||
    typeof body.detectImageChange !== "boolean" ||
    typeof body.ignoreDateTime !== "boolean"
  )
    return null;
  if (body.detectionAreaSelector !== null && typeof body.detectionAreaSelector !== "string") return null;
  return {
    detectTextChange: body.detectTextChange,
    detectImageChange: body.detectImageChange,
    ignoreDateTime: body.ignoreDateTime,
    detectionAreaSelector: body.detectionAreaSelector,
  };
}
function page<T extends { readonly id: number }>(items: readonly T[], url: URL, offset: boolean) {
  const size = Number(url.searchParams.get("size") ?? 20);
  const index = Number(url.searchParams.get("page") ?? 0);
  const cursor = url.searchParams.get("cursorId");
  const direction = url.searchParams.get("sortDirection") ?? "DESC";
  const ordered = [...items].sort((a, b) => (direction === "ASC" ? a.id - b.id : b.id - a.id));
  const start = offset
    ? index * size
    : cursor === null
      ? 0
      : Math.max(0, ordered.findIndex((item) => item.id === Number(cursor)) + 1);
  const data = ordered.slice(start, start + size);
  return offset
    ? { data, page: index, size, totalElements: items.length, totalPages: Math.ceil(items.length / size) }
    : {
        data,
        size,
        nextCursorId: data[data.length - 1]?.id ?? null,
        nextCursorValue: null,
        hasNext: start + size < items.length,
      };
}
export async function handleRequest(request: IncomingMessage, response: ServerResponse): Promise<void> {
  const url = new URL(request.url ?? "/", "http://127.0.0.1:4100");
  const path = url.pathname.replace(/^\/api\/v1/, "");
  const method = request.method ?? "GET";
  const session = /(?:^|;\s*)SESSION=([^;]+)/.exec(request.headers.cookie ?? "")?.[1] ?? "";
  let state = states.get(session);
  if (!state) {
    state = makeState();
    states.set(session, state);
  }
  let raw = "";
  for await (const chunk of request) raw += String(chunk);
  let parsed: unknown = {};
  try {
    parsed = raw ? JSON.parse(raw) : {};
  } catch (error) {
    if (!(error instanceof SyntaxError)) throw error;
    parsed = {};
  }
  const body = record(parsed) ? parsed : {};
  const authenticated =
    !invalidSessions.has(session) && (session.startsWith("fixture-normal-") || session.startsWith("fixture-admin-"));
  const role = session.startsWith("fixture-admin-") ? "ADMIN" : "NORMAL";
  const csrfHeader = request.headers["x-csrf-token"];
  const csrf = typeof csrfHeader === "string" ? csrfHeader : undefined;
  response.setHeader("content-type", "application/json");
  const send = (data?: unknown) => {
    response.end(data === undefined ? undefined : JSON.stringify(data));
  };
  const fail = (status: number, detail: string) => {
    response.statusCode = status;
    response.setHeader("content-type", "application/problem+json");
    response.end(JSON.stringify({ status, detail }));
  };
  const redirect = (location: string) => {
    response.statusCode = 302;
    response.setHeader("location", location);
    response.end();
  };
  if (path === "/health") {
    send();
    return;
  }
  if (path === "/__test/invalidate") {
    invalidSessions.add(url.searchParams.get("session") ?? "");
    send();
    return;
  }
  if (path === "/__test/fail-crawl") {
    const failedSession = url.searchParams.get("session") ?? "";
    const failed = states.get(failedSession) ?? makeState();
    const towerId = Number(url.searchParams.get("towerId"));
    failed.towers = failed.towers.map((item) => (item.id === towerId ? { ...item, status: "ERROR" } : item));
    states.set(failedSession, failed);
    send();
    return;
  }
  if (path === "/__test/records") {
    send(states.get(url.searchParams.get("session") ?? "")?.records ?? []);
    return;
  }
  state.records.push({ method, path: url.pathname, body, csrf });
  if (path === "/auth/csrf") {
    if (!session)
      response.setHeader("set-cookie", `SESSION=fixture-guest-${String(++sequence)}; Path=/; HttpOnly; SameSite=Lax`);
    send({ token: "csrf-fixture", headerName: "X-CSRF-TOKEN" });
    return;
  }
  if (path === "/oauth2/authorization/discord") {
    const loginSession = session || `fixture-guest-${String(++sequence)}`;
    const oauthState = `fixture-state-${String(++sequence)}`;
    oauthStates.set(loginSession, oauthState);
    if (!session) response.setHeader("set-cookie", `SESSION=${loginSession}; Path=/; HttpOnly; SameSite=Lax`);
    redirect(`https://discord.com/oauth2/authorize?state=${oauthState}`);
    return;
  }
  if (path === "/oauth2/callback/discord") {
    const expected = oauthStates.get(session);
    oauthStates.delete(session);
    if (url.searchParams.get("code") !== "fixture-code" || !expected || url.searchParams.get("state") !== expected) {
      redirect(`${frontendUrl}/login/callback?error=authorization_request_not_found`);
      return;
    }
    const next = `fixture-normal-oauth-${String(++sequence)}`;
    states.set(next, state);
    response.setHeader("set-cookie", `SESSION=${next}; Path=/; HttpOnly; SameSite=Lax`);
    redirect(`${frontendUrl}/login/callback`);
    return;
  }
  if (method !== "GET" && csrf !== "csrf-fixture") {
    fail(403, "CSRF 검증 실패");
    return;
  }
  if (path === "/towers/trending") {
    send([{ domain: "example.com", url: "https://example.com/jobs", detectionCount: 12 }]);
    return;
  }
  if (!authenticated) {
    fail(401, "인증이 필요해요.");
    return;
  }
  if (path.startsWith("/admin/") && role !== "ADMIN") {
    fail(403, "권한이 부족해요.");
    return;
  }
  if (path === "/auth/session") {
    send({ memberId: 7, role });
    return;
  }
  if (path === "/auth/logout") {
    states.delete(session);
    response.setHeader("set-cookie", "SESSION=; Max-Age=0; Path=/; HttpOnly");
    send();
    return;
  }
  if (path === "/member/7/test-notification" && method === "POST") {
    send();
    return;
  }
  if (path === "/member/7") {
    if (method === "PUT" && typeof body.nickname === "string" && typeof body.profileImageUrl === "string")
      state.member = { ...state.member, nickname: body.nickname, profileImageUrl: body.profileImageUrl };
    if (method === "DELETE") {
      states.delete(session);
      response.setHeader("set-cookie", "SESSION=; Max-Age=0; Path=/; HttpOnly");
      send();
      return;
    }
    send(state.member);
    return;
  }
  const query = url.searchParams.get("query") ?? "";
  if (path === "/member/7/towers" || path === "/admin/towers") {
    send(
      page(
        state.towers.filter((tower) => tower.name.startsWith(query)),
        url,
        path.startsWith("/admin/"),
      ),
    );
    return;
  }
  if (path === "/towers" && method === "POST") {
    const createdDetection = detection(body);
    if (
      typeof body.name !== "string" ||
      typeof body.url !== "string" ||
      typeof body.fetchInterval !== "string" ||
      typeof body.includeInStat !== "boolean" ||
      createdDetection === null ||
      !Array.isArray(body.conditions)
    ) {
      fail(400, "타워 요청 오류");
      return;
    }
    if (createdDetection.detectTextChange && body.conditions.length > 0) {
      fail(400, "모든 텍스트 변화와 키워드 조건은 함께 쓸 수 없어요.");
      return;
    }
    const id = ++sequence;
    state.towers.push({
      id,
      name: body.name,
      url: body.url,
      fetchInterval: body.fetchInterval,
      includeInStat: body.includeInStat,
      ...createdDetection,
      status: "RUNNING",
      faviconUrl: null,
      lastFetchedAt: null,
      lastCrawlerResultCode: null,
      lastNotifiedAt: null,
      latestAiSummary: null,
    });
    state.conditions.set(id, conditionsOf(body.conditions));
    send();
    return;
  }
  if (/^\/towers\/\d+\/snapshots\/\d+\/(previous-)?screenshot$/.test(path)) {
    response.setHeader("content-type", "image/svg+xml");
    response.end(
      "<svg xmlns='http://www.w3.org/2000/svg' width='1280' height='10000'><rect width='1280' height='10000' fill='white'/></svg>",
    );
    return;
  }
  const towerMatch = /^\/towers\/(\d+)(?:\/(conditions|snapshots|crawl-retry|pause|resume))?$/.exec(path);
  if (towerMatch) {
    const id = Number(towerMatch[1]);
    const tower = state.towers.find((item) => item.id === id);
    if (!tower) {
      fail(404, "타워가 없어요.");
      return;
    }
    if (towerMatch[2] === "conditions") {
      const items = state.conditions.get(id) ?? [];
      send(items);
      return;
    }
    if (towerMatch[2] === "crawl-retry" && method === "POST") {
      if (tower.status !== "ERROR") {
        fail(409, "크롤링에 실패한 타워만 다시 시도할 수 있어요.");
        return;
      }
      const retried: Tower = { ...tower, status: "RUNNING" };
      state.towers = state.towers.map((item) => (item.id === id ? retried : item));
      send(retried);
      return;
    }
    if (towerMatch[2] === "pause" && method === "POST") {
      if (tower.status === "PAUSED" || tower.status === "SUSPENDED") {
        fail(409, "이미 일시정지했거나 관리자가 정지한 타워는 일시정지할 수 없어요.");
        return;
      }
      const paused: Tower = { ...tower, status: "PAUSED" };
      state.towers = state.towers.map((item) => (item.id === id ? paused : item));
      send(paused);
      return;
    }
    if (towerMatch[2] === "resume" && method === "POST") {
      if (tower.status !== "PAUSED") {
        fail(409, "일시정지한 타워만 다시 시작할 수 있어요.");
        return;
      }
      const resumed: Tower = { ...tower, status: "READY" };
      state.towers = state.towers.map((item) => (item.id === id ? resumed : item));
      send(resumed);
      return;
    }
    if (towerMatch[2] === "snapshots") {
      const hoursAgo = (hours: number) => new Date(Date.now() - hours * 3_600_000).toISOString();
      send([
        {
          id: 1,
          detectedAt: hoursAgo(1),
          hasHighlightedScreenshot: true,
          hasPreviousHighlightedScreenshot: true,
          hasChangeOutsideScreenshot: false,
          hasDifferentText: true,
          hasDifferentImage: true,
          aiDiffSummary: "신규 채용 공고",
          notifiedAt: timestamp,
        },
        {
          id: 2,
          detectedAt: hoursAgo(26),
          hasHighlightedScreenshot: false,
          hasPreviousHighlightedScreenshot: false,
          hasChangeOutsideScreenshot: true,
          hasDifferentText: true,
          hasDifferentImage: false,
          aiDiffSummary: "마감된 공고 정리",
          notifiedAt: null,
        },
      ]);
      return;
    }
    if (method === "DELETE") {
      state.towers = state.towers.filter((item) => item.id !== id);
      send();
      return;
    }
    const updatedDetection = detection(body);
    if (
      method === "PUT" &&
      typeof body.name === "string" &&
      typeof body.fetchInterval === "string" &&
      typeof body.includeInStat === "boolean" &&
      updatedDetection !== null &&
      Array.isArray(body.conditions)
    ) {
      if (updatedDetection.detectTextChange && body.conditions.length > 0) {
        fail(400, "모든 텍스트 변화와 키워드 조건은 함께 쓸 수 없어요.");
        return;
      }
      if (tower.status === "SUSPENDED") {
        fail(403, "관리자가 정지한 타워는 바꿀 수 없어요.");
        return;
      }
      const updated: Tower = {
        ...tower,
        name: body.name,
        fetchInterval: body.fetchInterval,
        includeInStat: body.includeInStat,
        ...updatedDetection,
      };
      state.conditions.set(id, conditionsOf(body.conditions));
      state.towers = state.towers.map((item) => (item.id === id ? updated : item));
      send(updated);
      return;
    }
    send(tower);
    return;
  }
  if (path === "/admin/members") {
    send(
      page(
        state.members.filter((item) => item.nickname.startsWith(query)),
        url,
        true,
      ),
    );
    return;
  }
  const memberMatch = /^\/admin\/members\/(\d+)\/(roles|status)$/.exec(path);
  if (memberMatch) {
    const id = Number(memberMatch[1]);
    const member = state.members.find((item) => item.id === id);
    if (!member || member.deletedAt) {
      fail(404, "탈퇴한 회원");
      return;
    }
    const updated: AdminMember =
      memberMatch[2] === "roles" && (body.role === "NORMAL" || body.role === "ADMIN")
        ? { ...member, role: body.role }
        : {
            ...member,
            bannedAt: body.banned ? timestamp : null,
            banReason: body.banned && typeof body.banReason === "string" ? body.banReason : null,
          };
    state.members = state.members.map((item) => (item.id === id ? updated : item));
    send(updated);
    return;
  }
  const adminTower = /^\/admin\/towers\/(\d+)$/.exec(path);
  if (
    adminTower &&
    (body.status === "READY" || body.status === "ERROR" || body.status === "PAUSED" || body.status === "SUSPENDED")
  ) {
    const id = Number(adminTower[1]);
    const status = body.status;
    state.towers = state.towers.map((item) => (item.id === id ? { ...item, status } : item));
    send(state.towers.find((item) => item.id === id));
    return;
  }
  if (path === "/admin/stats/towers") {
    send({ totalCount: 1, readyCount: 1, errorCount: 0, runningCount: 0, pausedCount: 0, suspendedCount: 0 });
    return;
  }
  if (path === "/admin/stats/members") {
    send({ totalCount: 3, activeCount: 1, bannedCount: 1, deletedCount: 1 });
    return;
  }
  if (path === "/admin/stats/auth") {
    send({ signUps: { last7Days: 3, last30Days: 8 }, signIns: { last7Days: 12, last30Days: 40 } });
    return;
  }
  fail(404, "테스트 API 없음");
}

const server = createServer((request, response) => {
  void handleRequest(request, response);
});
server.listen(4100, "127.0.0.1");
process.on("SIGTERM", () => server.close());
