#!/usr/bin/env bash
input=$(cat)
command=$(jq -r '.tool_input.command // ""' <<<"$input")
grep -qE '(^|[;&|[:space:]])git( -C [^ ]+)? push' <<<"$command" || exit 0

cd "$(jq -r '.cwd' <<<"$input")" || exit 0
branch=$(git branch --show-current)
[[ -z $branch || $branch == main ]] && exit 0
git ls-remote --exit-code --heads origin "$branch" >/dev/null || exit 0

open_pr_count=$(gh pr list --head "$branch" --state open --json number --jq length) || exit 0
[[ $open_pr_count -gt 0 ]] && exit 0

jq -n --arg branch "$branch" '{
  hookSpecificOutput: {
    hookEventName: "PostToolUse",
    additionalContext: "\($branch) 브랜치에 열린 PR 이 없음. 작업이 끝났으면 AGENTS.md 의 브랜치와 PR 규칙에 따라 main 을 대상으로 PR 을 올릴 것"
  }
}'
