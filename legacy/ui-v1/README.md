# UI v1 — "Galeria" (kopia sprzed redesignu)

Snapshot całej warstwy UI aplikacji z commita `95994f4` (2026-09-01), zrobiony
przed przebudową interfejsu na system **KADR**.

Zawartość:
- `ui/`                — pełny pakiet `com.example.myapplication.ui` (ekrany + komponenty)
- `MainActivity.kt`    — stara nawigacja (HorizontalPager + pływający pill)
- `AndroidManifest.xml`

To jest **kopia referencyjna, nie moduł kompilowany** — leży poza `app/src`, więc
Gradle jej nie widzi. Logika (ViewModel/repo/serwisy) nie była kopiowana, bo
redesign jej nie zmienia.

## Przywrócenie starego wyglądu

```bash
git checkout ui-v1-galeria -- app/src/main/java/com/example/myapplication/ui \
                              app/src/main/java/com/example/myapplication/MainActivity.kt
```

albo ręcznie skopiować pliki z tego katalogu z powrotem do
`app/src/main/java/com/example/myapplication/`.
