#!/usr/bin/env bash
# Development aid for porting: prints the signatures of the Minecraft / loader classes listed in .ci/probe.txt
# (as this version names them) into $OUT/probe.txt. Lines:  javap <class> [grep-pattern]   |   ls <pattern>
jars=$(find build/moddev/artifacts ~/.gradle/caches -name '*.jar' 2>/dev/null | grep -E 'moddev/artifacts|neoforge-[0-9][^/]*-(universal|merged)|minecraft-patched' | grep -v sources | head -20)
merged=$(find build/moddev/artifacts -name '*.jar' 2>/dev/null | grep -v sources | tr '\n' ':')
{
  echo "jars:"; find build/moddev/artifacts -type f 2>/dev/null
  while read -r cmd a b; do
    [ -z "$cmd" ] && continue
    echo; echo "##### $cmd $a $b"
    case "$cmd" in
      javap) if [ -n "$b" ]; then javap -p -cp "$merged" "$a" 2>&1 | grep -E "$b|^(public|final|abstract|class|interface)" ; else javap -p -cp "$merged" "$a" 2>&1; fi ;;
      ls) for j in $(echo "$merged" | tr ':' ' '); do unzip -Z1 "$j" 2>/dev/null | grep -E "$a" | head -80; done ;;
    esac
  done < ../.ci/probe.txt
} > "$OUT/probe.txt" 2>&1
wc -l "$OUT/probe.txt"
