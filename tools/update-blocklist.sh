#!/usr/bin/env bash
# Refreshes app/src/main/assets/blocklist.txt from the AdAway hosts list.
set -euo pipefail
cd "$(dirname "$0")/.."
OUT=app/src/main/assets/blocklist.txt
TMP=$(mktemp)
curl -sSf https://raw.githubusercontent.com/AdAway/adaway.github.io/master/hosts.txt -o "$TMP"
{
  echo "# Ad/tracker host blocklist for PicoBrowser (one domain per line; subdomains are matched too)."
  echo "# Derived from the AdAway default blocklist: https://github.com/AdAway/adaway.github.io"
  echo "# License: CC Attribution 3.0 (https://creativecommons.org/licenses/by/3.0/)"
  echo "# Refresh with tools/update-blocklist.sh"
  awk '/^127\.0\.0\.1[ \t]/ || /^0\.0\.0\.0[ \t]/ {print tolower($2)}' "$TMP" | grep -v -E '^(localhost|localhost\.localdomain)$' | sort -u
} > "$OUT"
rm -f "$TMP"
echo "Wrote $(wc -l < "$OUT") lines to $OUT"
