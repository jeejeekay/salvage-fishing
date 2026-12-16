#!/usr/bin/env bash
# Development aid for porting: prints the signatures of the Minecraft / loader classes listed in .ci/probe.txt
# (as this version names them) into $OUT/probe.txt. Lines:  javap <class> [grep-pattern]   |   ls <pattern>
merged=$(find build/moddev/artifacts -name '*.jar' 2>/dev/null | grep -v sources | tr '\n' ':')
# the loader's own jars (NeoForge / FML / event bus) from Gradle's cache
merged="$merged$(find ~/.gradle/caches/modules-2/files-2.1 -path '*net.neoforged*' -name '*.jar' 2>/dev/null | grep -vE 'sources|javadoc|installer|userdev' | tr '\n' ':')"
{
  echo "jars:"; find build/moddev/artifacts -type f 2>/dev/null
  while read -r cmd a b; do
    [ -z "$cmd" ] && continue
    echo; echo "##### $cmd $a $b"
    case "$cmd" in
      javap) if [ -n "$b" ]; then javap -p -cp "$merged" "$a" 2>&1 | grep -E "$b|^(public|final|abstract|class|interface)" ; else javap -p -cp "$merged" "$a" 2>&1; fi ;;
      javapall) for c in $(for j in $(echo "$merged" | tr ':' ' '); do unzip -Z1 "$j" 2>/dev/null | grep -E "$a" ; done | grep '\.class$' | sort -u | head -${b:-12}); do javap -p -cp "$merged" "$(echo "${c%.class}" | tr '/' '.')" 2>&1; done ;;
      ls) for j in $(echo "$merged" | tr ':' ' '); do unzip -Z1 "$j" 2>/dev/null | grep -E "$a" | head -80; done ;;
    esac
  done < ../.ci/probe.txt
} > "$OUT/probe.txt" 2>&1
wc -l "$OUT/probe.txt"
