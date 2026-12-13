#!/bin/bash
# Decodes every course file of the website's API with the app's Kotlin models (shared/.../models),
# the same check as the iOS app's tools/check-models.sh. Run it after the website's data or the
# models change:
#   ./tools/check-models.sh [path to the website's site/api/v1]
set -euo pipefail
here="$(cd "$(dirname "$0")/.." && pwd)"
api="$(cd "${1:-$here/../Languages Website/site/api/v1}" && pwd)"
if [ -z "${JAVA_HOME:-}" ] && [ -d "/Applications/Android Studio.app/Contents/jbr/Contents/Home" ]; then
  export JAVA_HOME="/Applications/Android Studio.app/Contents/jbr/Contents/Home"
fi
cd "$here"
./gradlew --console=plain :shared:desktopTest --tests "*DecodeCheck*" --rerun -PcourseApi="$api" 2>&1 | grep -E "✓|✗|problems|FAILED|e: "
python3 "$here/tools/check-ui.py" "$api"
