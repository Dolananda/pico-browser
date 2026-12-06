#!/usr/bin/env bash
# Refreshes app/src/main/assets/blocklist.txt from the AdAway hosts list,
# pruning subdomains already covered by a parent domain in the list.
set -euo pipefail
cd "$(dirname "$0")/.."
OUT=app/src/main/assets/blocklist.txt
TMP=$(mktemp)
curl -sSf [https://raw.githubusercontent.com/AdAway/adaway.github.io/master/hosts.txt](https://raw.githubusercontent.com/AdAway/adaway.github.io/master/hosts.txt) -o "$TMP"
{
  echo "# Ad/tracker host blocklist for PicoBrowser (one domain per line; subdomains are matched too)."
  echo "# Derived from the AdAway default blocklist: [https://github.com/AdAway/adaway.github.io](https://github.com/AdAway/adaway.github.io)"
  echo "# License: CC Attribution 3.0 ([https://creativecommons.org/licenses/by/3.0/](https://creativecommons.org/licenses/by/3.0/))"
  echo "# Refresh with tools/update-blocklist.sh"
  tr -d '\r' < "$TMP" \
    | awk '/^127\.0\.0\.1[ \t]/ || /^0\.0\.0\.0[ \t]/ {print tolower($2)}' \
    | grep -v -E '^(localhost|localhost\.localdomain)$' \
    | awk -F. '{out=$NF; for(i=NF-1;i>=1;i--) out=out"."$i; print out}' \
    | LC_ALL=C sort -u \
    | awk 'prev=="" || index($0, prev".")!=1 {print; prev=$0}' \
    | awk -F. '{out=$NF; for(i=NF-1;i>=1;i--) out=out"."$i; print out}' \
    | LC_ALL=C sort -u
} > "$OUT"
rm -f "$TMP"
echo "Wrote $(wc -l < "$OUT") lines to $OUT"
