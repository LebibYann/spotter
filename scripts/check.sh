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

# Parallel branches would collide on V2, V3... A timestamp version cannot collide (D26).
migration_name='^V[0-9]{12}__[a-z0-9_]+\.sql$'
step "Migration names"
for name in V2__add_users.sql V202612151030__Add_users.sql V2026121510__add_users.sql; do
	if printf '%s\n' "$name" | grep -Eq "$migration_name"; then
		echo "The migration name check accepted '$name', which it must reject." >&2
		exit 1
	fi
done
bad=$(find api/src/main/resources/db/migration -name '*.sql' -exec basename {} \; | grep -Ev "$migration_name" || true)
if [ -n "$bad" ]; then
	echo "Name each migration V<yyyyMMddHHmm>__<what_it_does>.sql:" >&2
	printf '    %s\n' $bad >&2
	exit 1
fi
echo "every migration is named V<yyyyMMddHHmm>__<what_it_does>.sql"

if [ -f api/pom.xml ]; then
	step "Back end: build, tests, Modulith, JaCoCo"
	(cd api && ./mvnw -B -ntp verify)
fi
if [ -f web/package.json ]; then
	step "Front end: lint, tests, build"
	(cd web && npm ci && npm run lint && npm test -- --watch=false && npm run build)
fi

# The milestone journey (D19) runs on the compose stack, under its own project name so that it
# never stops or wipes a stack you started yourself. It still needs ports 4200, 8080, 8025 and 4443.
if [ -f web/playwright.config.ts ]; then
	step "Milestone journey: compose stack and Playwright"
	# The images reuse the jar and the web build made above instead of downloading everything again.
	journey() { docker compose -p spotter-journey -f compose.yaml -f compose.prebuilt.yaml "$@"; }
	trap 'rm -f "$planted"; journey down -v --remove-orphans >/dev/null 2>&1 || true' EXIT
	(cd web && npx playwright install ${CI:+--with-deps} chromium)
	journey up --build -d
	tries=0
	until curl -fsS http://localhost:4200/actuator/health 2>/dev/null | grep -q '"UP"'; do
		tries=$((tries + 1))
		if [ "$tries" -gt 90 ]; then
			echo "The stack did not come up within 3 minutes." >&2
			journey logs --tail 80 api >&2
			exit 1
		fi
		sleep 2
	done
	if ! (cd web && npx playwright test); then
		journey logs --tail 80 api >&2
		exit 1
	fi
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
# A force-push replaces the old head, so the range has no base. Check the pushed commit alone.
if [ -n "$range" ] && ! git cat-file -e "${range%%..*}^{commit}" 2>/dev/null; then
	range=${range#*..}^!
fi
if [ -n "$range" ]; then
	step "Commit messages ($range)"
	scripts/commit-lint.sh "$range"
fi

printf '\nAll checks passed.\n'
