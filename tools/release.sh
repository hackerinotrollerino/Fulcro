#!/usr/bin/env bash
# Pubblica una versione: le app installate la trovano da sole. Uso: tools/release.sh 0.2.0 "Cosa cambia"
# Le note vanno scritte per chi usa l'app: le legge nella schermata Oggi.
# Serve keystore.properties nella radice (mai in git) e gh collegato all'account.
set -euo pipefail
cd "$(dirname "$0")/.."
name="$1"; notes="$2"
[ -f keystore.properties ] || { echo "Manca keystore.properties: senza la stessa firma l'aggiornamento non si installa."; exit 1; }
[ -z "$(git status --porcelain)" ] || { echo "Ci sono modifiche non salvate in git."; exit 1; }
last=$(gh release list --limit 1 --json tagName --jq '.[0].tagName // ""')
code=$(sed -n 's/^fulcro.codice=//p' gradle.properties | tr -d '\r')
if [ -n "$last" ]; then
  [ "$last" != "v$name" ] || { echo "La versione $name esiste gia'."; exit 1; }
  code=$((code + 1))
fi
sed -i "s/^fulcro.codice=.*/fulcro.codice=$code/; s/^fulcro.versione=.*/fulcro.versione=$name/" gradle.properties
# Le stesse note che si leggono su GitHub compaiono nell'app dopo l'aggiornamento.
printf '%s\n' "$notes" > app/src/main/assets/novita.txt
./gradlew :core:test :app:testDebugUnitTest :wear:testDebugUnitTest :app:lintDebug :wear:lintDebug :updates:lintDebug :app:assembleRelease :wear:assembleRelease --console=plain -q
out=build/release; rm -rf "$out"; mkdir -p "$out"
cp app/build/outputs/apk/release/app-release.apk "$out/fulcro-telefono.apk"
cp wear/build/outputs/apk/release/wear-release.apk "$out/fulcro-orologio.apk"
sum() { sha256sum "$out/$1" | cut -d' ' -f1; }
printf '{"code":%s,"name":"%s","phone":{"file":"fulcro-telefono.apk","sha256":"%s"},"watch":{"file":"fulcro-orologio.apk","sha256":"%s"}}\n' \
  "$code" "$name" "$(sum fulcro-telefono.apk)" "$(sum fulcro-orologio.apk)" > "$out/versione.json"
if [ -n "$(git status --porcelain)" ]; then git commit -qam "Versione $name"; fi
git push -q origin HEAD
gh release create "v$name" "$out"/* --title "Fulcro $name" --notes "$notes" --target "$(git rev-parse HEAD)"
