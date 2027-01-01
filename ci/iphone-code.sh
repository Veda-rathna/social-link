#!/usr/bin/env bash
# Says whether the newest push to a pull request changed iPhone code: "true" or "false".
# Shared code is not in this list, because "iPhone quick check" compiles it for the iPhone on every pull request.
# Usage: ci/iphone-code.sh <base commit> <commit before the push, or nothing> <newest commit>
set -euo pipefail
base=$1 before=$2 head=$3

# A tag in the message has already started the full test for this commit.
if git log -1 --format=%B "$head" | grep -qF -e '[test iphone]' -e '[test all]'; then echo false; exit 0; fi

# A new pull request, or one with a rewritten history, counts as a whole.
if [ -n "$before" ] && git merge-base --is-ancestor "$before" "$head" 2>/dev/null; then
  changed=$(git diff --name-only "$before" "$head")
else
  changed=$(git diff --name-only "$base...$head")
fi
# skikoMain is the code that only the iPhone and computers use. The last four can break the iPhone build itself.
if grep -qE '^(iosApp/|shared/src/(ios|skiko)|ci/iphone\.sh$|shared/build\.gradle\.kts$|gradle/|gradle\.properties$)' <<<"$changed"; then echo true; else echo false; fi
