#!/usr/bin/env bash
# Xcode "Compile Kotlin Framework" phase: builds Shared.framework for the current
# SDK/arch/configuration into apps/mobile/shared/build/xcode-frameworks.
# Xcode does not inherit the devenv toolchain, so Gradle runs through direnv
# (`direnv allow` once at the repo root) or, failing that, `devenv shell`.
set -euo pipefail

# IntelliJ sets OVERRIDE_KOTLIN_BUILD_IDE_SUPPORTED=YES and is meant to build the framework
# itself, but it can leave a stale one (e.g. for a device), and Swift then fails on missing
# Kotlin members. Gradle always runs here; it is incremental, so a second run is quick.

export PATH="/etc/profiles/per-user/$USER/bin:/run/current-system/sw/bin:/nix/var/nix/profiles/default/bin:$HOME/.nix-profile/bin:$PATH"
cd "$SRCROOT/../../.."

task=":apps:mobile:shared:embedAndSignAppleFrameworkForXcode"
if command -v direnv >/dev/null 2>&1; then
  exec direnv exec . gradle "$task"
elif command -v devenv >/dev/null 2>&1; then
  exec devenv shell -- gradle "$task"
else
  echo "error: neither direnv nor devenv is on PATH; see docs/AGENTS.md" >&2
  exit 1
fi
