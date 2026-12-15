# Flipka — proste fiszki na Androida i PWA z głosem

Uniwersalna, lekka aplikacja do nauki z fiszek (prostsza alternatywa dla Anki) z natywną aplikacją **Android (Kotlin + Jetpack Compose)** oraz katalogiem talii JSON hostowanym na **GitHub Pages**.

## Wersja Android (APK)

Natywna aplikacja Android znajduje się w folderze `android/`.

### Najważniejsze funkcje
1. **Trwałe powiadomienia i kropka na ikonie** — Flipka codziennie o wybranej godzinie (domyślnie `09:00`, konfigurowalne w **Ustawieniach**) oraz w tle przez `WorkManager` sprawdza, ile masz fiszek na dziś. Dopóki pozostają fiszki do nauki, na pasku i ikonie aplikacji utrzymuje się powiadomienie z licznikiem. Po ukończeniu limitu dziennego / powtórek powiadomienie i kropka **znikają automatycznie**.
2. **Talie pobierane z GitHub Pages** — przycisk **`+`** pobiera katalog z `https://pankrzysztofb.github.io/flipka/decks/index.json`. Po zainstalowaniu talie działają w **100% offline**, a przy otwarciu aplikacji w tle sprawdzane są aktualizacje.
3. **Prosty SRS + dzienny limit nowych fiszek** — 3 oceny (**Powtórz** / **Trudne** / **Znam**) z odstępami **dziś → 1 dzień → 3 dni → 7 dni → 14 dni → 30 dni**, dzienny limit nowych fiszek (domyślnie 10 + przycisk **+5 nowych na dziś**) oraz przyciski ocen odblokowywane dopiero po odwróceniu fiszki.
4. **Natywny syntezator mowy Android TTS** — czytanie normalne i wolne (`🐢 Wolniej`), wybór głosu dla języka talii, suwak tempa i tryb automatycznego czytania.
5. **Kopia zapasowa JSON** — w **Ustawieniach** możesz wyeksportować i przywrócić postęp SRS do pliku JSON.

### Instalacja i automatyczne budowanie APK (GitHub Actions)
Workflow [`.github/workflows/build-apk.yml`](.github/workflows/build-apk.yml) uruchamia się automatycznie przy zmianach w `android/` (lub ręcznie z zakładki **Actions → Build Android APK → Run workflow**), uruchamia testy SRS, buduje `flipka-android.apk` i publikuje go w **GitHub Releases (`android-latest`)**:

- Bezpośredni link do najnowszego APK:
  `https://github.com/pankrzysztofb/flipka/releases/download/android-latest/flipka-android.apk`

> **Wskazówka (bezproblemowe aktualizacje APK bez utraty danych):**
> Android wymaga, aby kolejna wersja APK była podpisana tym samym kluczem. Aby kolejne buildy z GitHub Actions nadpisywały aplikację bez odinstalowywania, wygeneruj raz klucz i dodaj 4 sekrety w **Settings → Secrets and variables → Actions**:
> - `FLIPKA_KEYSTORE_BASE64` — zakodowany w base64 plik `.keystore`
> - `FLIPKA_KEYSTORE_PASSWORD`
> - `FLIPKA_KEY_ALIAS`
> - `FLIPKA_KEY_PASSWORD`
>
> Przykładowe wygenerowanie klucza:
> ```bash
> keytool -genkey -v -keystore flipka.keystore -alias flipka -keyalg RSA -keysize 2048 -validity 10000
> base64 -w 0 flipka.keystore
> ```

### Budowanie lokalne (CLI)
```bash
cd android
./gradlew testDebugUnitTest assembleRelease
```
Gotowy plik APK pojawi się w `android/app/build/outputs/apk/release/app-release.apk`.

---

## Katalog talii na GitHub Pages

Repozytorium utrzymuje folder `decks/` na GitHub Pages (działa też dotychczasowa wersja PWA w katalogu głównym):

### Dodawanie nowej talii
1. Utwórz nowy plik w `decks/<nazwa-talii>.json`.
2. Dopisz wpis o nowej talii w `decks/index.json` (`id`, `title`, `subtitle`, `emoji`, `lang`, opcjonalnie `cardCount`, `file`).
3. Zrób `git push` — po publikacji na GitHub Pages otwórz przycisk **`+`** w aplikacji Android i zainstaluj nową talię (bez potrzeby przebudowywania APK).

### Schemat pliku talii (`decks/*.json`)
- `id` (string): unikalny identyfikator talii
- `title`, `subtitle` (opcjonalne), `emoji` (opcjonalne): nazwa i opis talii
- `lang` (opcjonalne): kod języka syntezatora mowy (np. `pl-PL`, `en-US`, `en-GB`)
- `tts` (opcjonalne, domyślnie `true`): ustaw `false`, aby ukryć przyciski głosowe
- `ttsSide` (opcjonalne): `'front'` (domyślnie) lub `'back'` — strona czytana, gdy karta nie ma pola `tts`
- `promptText`, `backLabel`, `backHint`, `tipLabel` (opcjonalne): własne etykiety na fiszce
- `categories` (opcjonalne): słownik kategorii `{ "klucz": "Etykieta" }`
- `groupLabel`, `groupPrefix`, `groupTitles`, `groupCumulative`, `groupCumulativeLabel`, `groupExactLabel` (opcjonalne): opcjonalne grupowanie kart (np. poziomy, rozdziały, tomy)
- `cards` (tablica): obiekty `{ id, front, back, freq?, tts?, group?, category?, desc?, tip? }`
