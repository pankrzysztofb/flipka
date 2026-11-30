# Flipka — proste fiszki PWA z głosem

Lekka aplikacja do nauki z fiszek (prostsza alternatywa dla Anki), działająca 100% offline na telefonie jako PWA i zasilana plikami JSON w folderze `decks/`.

## Publikacja na GitHub Pages
1. Wrzuć zawartość tego folderu do nowego repozytorium na GitHubie (np. `flipka`).
2. Wejdź w **Settings → Pages → Build and deployment → Source: Deploy from a branch (`main` / `/root`)**.
3. Po ~1 minucie otwórz link `https://<twój-nick>.github.io/flipka/` na telefonie i zainstaluj aplikację.

## Dodawanie nowej talii (np. w Antigravity)
1. Utwórz nowy plik w `decks/<nazwa-talii>.json` według schematu z `decks/harry-potter-wymowa.json`.
2. Dopisz wpis o nowej talii w `decks/index.json`.
3. Zrób `git push` — po publikacji na GitHub Pages kliknij **„↻ Odśwież talie”** w aplikacji na telefonie.

### Schemat pliku talii (`decks/*.json`)
- `id` (string): unikalny identyfikator (używany do zapisu postępów w `localStorage`)
- `title`, `subtitle`, `emoji`: nazwa i opis talii
- `lang` (string): kod języka syntezatora mowy (np. `pl-PL`, `en-US`, `en-GB`)
- `promptText`, `backLabel`, `backHint`, `tipLabel` (opcjonalne): etykiety na fiszce
- `groupLabel`, `groupPrefix`, `groupTitles` (opcjonalne): filtr grup/poziomów/tomów
- `categories` (opcjonalne): słownik kategorii `{ "klucz": "Etykieta" }`
- `cards` (tablica): obiekty `{ id, freq, front, back, tts, group?, category?, tip? }`
