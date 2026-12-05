#!/usr/bin/env bash
command=$(jq -r '.tool_input.command // ""')
if grep -qE -- '--no-verify|git( -c [^ ]+)* commit( [^ ]+)* -[a-zA-Z]*n|core\.hooksPath' <<<"$command"; then
  echo "git 훅과 lint 를 건너뛰는 명령은 쓸 수 없어요." >&2
  exit 2
fi
