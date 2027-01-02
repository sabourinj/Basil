#!/bin/sh
# Branch, uncommitted changes, unpushed commits and version of every Basil repo.
# Run from anywhere; the repos are this hub's siblings.
cd "$(dirname "$0")/../.." || exit 1

version() {
	case "$1" in
		basil-server)  sed -n 's/^version: *"\{0,1\}\([^"]*\)"\{0,1\}/\1/p' basil-server/server/config.yaml ;;
		basil-web)     sed -n 's/^version: *"\{0,1\}\([^"]*\)"\{0,1\}/\1/p' basil-web/basil/config.yaml ;;
		basil-android) sed -n 's/^app-version-name *= *"\(.*\)"/\1/p' basil-android/gradle/libs.versions.toml ;;
		basil-ios)     grep -o 'MARKETING_VERSION = [^;]*' basil-ios/Basil.xcodeproj/project.pbxproj | head -1 | sed 's/.*= //' ;;
		basil-ha)      sed -n 's/^ *"version": *"\(.*\)"/\1/p' basil-ha/custom_components/basil/manifest.json ;;
		*)             echo "-" ;;
	esac
}

printf '%-15s %-28s %-7s %-14s %s\n' REPO BRANCH DIRTY AHEAD/BEHIND VERSION
for r in Basil basil-server basil-web basil-android basil-capture basil-bulk basil-ha basil-ios; do
	if [ ! -d "$r/.git" ]; then printf '%-15s (missing)\n' "$r"; continue; fi
	branch=$(git -C "$r" branch --show-current)
	dirty=$(git -C "$r" status --porcelain | wc -l | tr -d ' ')
	ab=$(git -C "$r" rev-list --left-right --count '@{upstream}...HEAD' 2>/dev/null | awk '{print "+" $2 " -" $1}')
	printf '%-15s %-28s %-7s %-14s %s\n' "$r" "$branch" "$dirty" "${ab:-no upstream}" "$(version "$r")"
done
