#!/bin/zsh
# Publish an update. Every Lumen that was installed from a release offers it within a few hours.
#   ./release.sh 0.2.0 ["What changed"]
set -eu
cd "${0:A:h}"

version=${1:-}
notes=${2:-"Lumen $version"}
die() { echo "release: $1" >&2; exit 1 }

[[ $version =~ '^[0-9]+\.[0-9]{1,2}\.[0-9]{1,2}$' ]] || die "usage: ./release.sh MAJOR.MINOR.PATCH [notes]"
[[ -f ~/.android/lumen/keystore.properties ]] || die "signing key missing from ~/.android/lumen"
[[ $(git branch --show-current) == main ]] || die "switch to main first"
[[ -z $(git status --porcelain) ]] || die "commit your changes first"
git remote get-url origin >/dev/null 2>&1 || die "no GitHub remote"
git fetch -q origin --tags
[[ -z $(git tag -l "v$version") ]] || die "v$version already exists"

current=$(sed -n 's/^lumen\.version=//p' gradle.properties)
if [[ $version != $current ]]; then
  [[ $(printf '%s\n' $current $version | sort -V | tail -1) == $version ]] || die "$version is older than $current"
fi

export JAVA_HOME=${LUMEN_JAVA_HOME:-/opt/homebrew/opt/openjdk@21/libexec/openjdk.jdk/Contents/Home}
./gradlew :app:assembleRelease -Plumen.version=$version --console=plain -q
apk=build/lumen.apk
mkdir -p build
cp app/build/outputs/apk/release/app-release.apk $apk

if [[ $version != $current ]]; then
  sed -i '' "s/^lumen\.version=.*/lumen.version=$version/" gradle.properties
  git commit -qm "Release $version" gradle.properties
fi
git tag "v$version"
git push -q origin main "v$version"
gh release create "v$version" $apk --verify-tag --title "Lumen $version" --notes "$notes"
