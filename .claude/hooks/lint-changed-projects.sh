#!/usr/bin/env bash
set -uo pipefail
cd "$(git rev-parse --show-toplevel)"

changed_paths=$( { git diff --name-only HEAD; git ls-files --others --exclude-standard; } | sort -u)
changed_in() {
  grep -q "^$1/" <<<"$changed_paths"
}

failures=""
run_lint() {
  local project=$1
  shift
  local output
  if ! output=$(cd "$project" && "$@" 2>&1); then
    failures+=$'\n'"[$project] $*"$'\n'"$(tail -n 60 <<<"$output")"$'\n'
  fi
}

if changed_in backend; then
  daemon_option=$(changed_in backend/detekt-rules && echo --no-daemon || echo --daemon)
  run_lint backend sh ./gradlew -q "$daemon_option" compileTestKotlin detekt :detekt-rules:test  
fi
changed_in lint && run_lint lint sh -c 'npm run --silent lint && npm test --silent'
changed_in crawler && run_lint crawler npm run --silent lint
changed_in frontend && run_lint frontend npm run --silent lint

if [[ -n $failures ]]; then
  echo "lint 를 통과하지 못했어요. 규칙을 끄거나 우회하지 말고 코드를 고쳐야 해요.$failures" >&2
  exit 2
fi
