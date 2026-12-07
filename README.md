# Flipka — proste fiszki PWA z głosem

Uniwersalna, lekka aplikacja do nauki z fiszek (prostsza alternatywa dla Anki) działająca na telefonie jako PWA. Pierwszy ekran pokazuje listę zainstalowanych na urządzeniu talii (działających w 100% offline), a przycisk **`+`** otwiera katalog online z taliami dostępnymi do pobrania.

## Jak to działa
1. **Lista talii (ekran główny)** — wyświetla zainstalowane lokalnie talie wraz z licznikiem **„Do powtórki dziś”** i paskiem utrwalonych fiszek. Działa w pełni offline (dane talii zapisywane są w `IndexedDB`, a harmonogram powtórek w `localStorage`).
2. **Katalog talii (`+`)** — pobiera listę dostępnych talii z `decks/index.json` (wymaga internetu) i pozwala zainstalować, zaktualizować lub usunąć wybrane talie.
3. **Ekran nauki z prostym SRS** — 3 oceny (**Powtórz** / **Trudne** / **Znam**) z automatycznymi odstępami (**dziś → 1 dzień → 3 dni → 7 dni → 14 dni → 30 dni**), ponownym pojawianiem się trudnych kart w bieżącej sesji, syntezatorem mowy oraz zwijanymi filtrami dopasowującymi się do danej talii.
4. **Ustawienia (⚙️)** — dzienny limit nowych fiszek (domyślnie **10 dziennie**, możliwość ustawienia własnej liczby lub trybu bez limitu + przycisk **+5 nowych na dziś**) oraz **kropka powiadomień** na karcie przeglądarki (favicon) i na ikonie aplikacji PWA (App Badging API), dopóki pozostają fiszki do nauki.

## Publikacja na GitHub Pages
1. Wrzuć zawartość tego folderu do repozytorium na GitHubie (np. `flipka`).
2. Wejdź w **Settings → Pages → Build and deployment → Source: Deploy from a branch (`main` / `/root`)**.
3. Otwórz link `https://<twój-nick>.github.io/flipka/` na telefonie i zainstaluj aplikację.

## Dodawanie nowej talii
1. Utwórz nowy plik w `decks/<nazwa-talii>.json`.
2. Dopisz wpis o nowej talii w `decks/index.json` (`id`, `title`, `subtitle`, `emoji`, `lang`, opcjonalnie `cardCount`, `file`).
3. Zrób `git push` — po publikacji na GitHub Pages otwórz przycisk **`+`** w aplikacji i zainstaluj nową talię.

### Schemat pliku talii (`decks/*.json`)
- `id` (string): unikalny identyfikator talii
- `title`, `subtitle` (opcjonalne), `emoji` (opcjonalne): nazwa i opis talii
- `lang` (opcjonalne): kod języka syntezatora mowy (np. `pl-PL`, `en-US`, `en-GB`)
- `tts` (opcjonalne, domyślnie `true`): ustaw `false`, aby ukryć przyciski głosowe
- `ttsSide` (opcjonalne): `'front'` (domyślnie) lub `'back'` — strona czytana, gdy karta nie ma pola `tts`
- `promptText`, `backLabel`, `backHint`, `tipLabel` (opcjonalne): własne etykiety na fiszce
- `categories` (opcjonalne): słownik kategorii `{ "klucz": "Etykieta" }`
- `groupLabel`, `groupPrefix`, `groupTitles`, `groupCumulative`, `groupCumulativeLabel`, `groupExactLabel` (opcjonalne): opcjonalne grupowanie kart (np. poziomy, rozdziały, tomy)
- `cards` (tablica): obiekty `{ id, front, back, freq?, tts?, group?, category?, tip? }`
