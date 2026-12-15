#!/bin/sh
# Runs the checks CI runs, in the order CI runs them. CI runs this file and nothing else.
# Commit messages are checked over $CHECK_RANGE, default origin/main..HEAD. Set it empty to skip.
set -eu

root=$(cd "$(dirname "$0")/.." && pwd)
cd "$root"
step() { printf '\n==> %s\n' "$*"; }

# A gate that has never been seen to fail is not a gate.
step "Commit lint rejects planted messages"
planted=$(mktemp)
trap 'rm -f "$planted"' EXIT
for message in 'Add stuff' 'feat: Add stuff' 'feat(engine): add stuff' \
	'feat(api): add a subject that runs well past the seventy-two character limit'; do
	printf '%s\n' "$message" >"$planted"
	if scripts/commit-lint.sh --file "$planted" >/dev/null 2>&1; then
		echo "The commit lint accepted '$message', which it must reject." >&2
		exit 1
	fi
	echo "rejected: $message"
done
printf 'feat(api): publish a new program version\n' >"$planted"
scripts/commit-lint.sh --file "$planted"
echo "accepted: feat(api): publish a new program version"

# The next steps start running once the code exists, at milestone 1.
if [ -f api/pom.xml ]; then
	step "Back end: build, tests, Modulith, JaCoCo"
	(cd api && ./mvnw -B -ntp verify)
fi
if [ -f web/package.json ]; then
	step "Front end: lint, tests, build"
	(cd web && npm ci && npm run lint && npm test -- --watch=false && npm run build)
fi

range=${CHECK_RANGE-origin/main..HEAD}
if [ "${CHECK_RANGE+set}" != set ] && ! git rev-parse --verify --quiet origin/main >/dev/null; then
	step "Commit messages (skipped: there is no origin/main to compare with yet)"
	range=
fi
# GitHub sends an all-zero "before" for the first push to a branch.
zero=0000000000000000000000000000000000000000
case $range in
"$zero"..*) range=${range#"$zero"..} ;;
esac
if [ -n "$range" ]; then
	step "Commit messages ($range)"
	scripts/commit-lint.sh "$range"
fi

printf '\nAll checks passed.\n'
