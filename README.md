# Bubble Intelligence 0.1 Developer Preview · Neural Edition

**Intelligence everywhere.**

Nativní Android projekt v Kotlinu a Jetpack Compose. Varianta Neural Edition má balíček `com.bubble.intelligence.neural`, takže ji lze instalovat vedle dřívější Bubble Intelligence Preview.

## Co používat v aplikaci

- **Domů** nabízí Neural Orb, místní příkazy, odpočet a diktování, pokud zařízení má místní balíček češtiny nebo angličtiny. Volitelná hlasová odpověď používá místní Android TTS.
- **Bubble Circle** otevře systémový výběr obrázku nebo požádá Android o souhlas se zachycením obrazovky. Před pořízením snímku máš přibližně šest sekund na přepnutí do cílové aplikace. V Bubble zakroužkuj oblast, vyřízni ji a přečti její text. Tlačítko pro vyhledávání odešle rozpoznaný text do vybraného vyhledávače či prohlížeče.
- **Live Vision** zapne náhled kamery po povolení a tlačítkem přečte aktuální kamerový snímek. Rozpoznávání latinky běží lokálně včetně OCR pro PDF a uložené snímky. Z kamery se po opuštění stránky odpojí zdroj.
- **Agent Center** přijímá místní vícekrokový plán. Každý krok patří na vlastní řádek, například `poznámka Připravit prezentaci` a `časovač 10`. Nejprve zapni trezor, chceš-li vytvářet poznámky. Poslední krok může otevřít konkrétní aplikaci nebo návrh události, který se ukládá až v kalendáři.
- **Island Studio** zapne plovoucí Island po povolení překryvu. Pro navigaci a média si navíc vyžádá přístup k oznámením. Dostupná navigační šipka s odhadem vzdálenosti je uvnitř orbu.
- **Paměť** má šifrovaný trezor, časovou osu úprav, hledání, export do textu, ruční kontrolu a odstranění duplicit. **Workspace** má místní úkoly a čtečku PDF a TXT.
- **Nastavení** nabízí Voice Studio, grafické profily, role Android asistenta, oprávnění, mazání dat a Bubble Lab.

## Sestavení

Potřebuješ JDK 17, Android SDK Platform 35 a Build Tools 34.0.0. Gradle wrapper používá Gradle 8.7, AGP 8.6.1 a Kotlin 2.0.21. Nastav cestu k již připravenému a licencovanému SDK v Android Studio nebo pomocí `ANDROID_HOME`. Lokální SDK lze také zapsat do ignorovaného souboru `local.properties`.

```bash
./gradlew :app:assembleDebug :app:testDebugUnitTest :app:lintDebug
./gradlew :app:assembleDebugAndroidTest
```

Debug APK se standardně vytváří v `app/build/outputs/apk/debug/app-debug.apk`. Pro instalaci na připojený testovací telefon použij `adb install -r app/build/outputs/apk/debug/app-debug.apk`. Vývojové APK není distribuční balíček Google Play.

## Gemini a Gemini Live

Gemini Developer API a Gemini Live jsou v uživatelském buildu **Blocked**. [Aktuální podmínky Google](https://ai.google.dev/gemini-api/terms) stanovují užívání Developer API od 18 let a pro zpřístupnění API klienta uživatelům v EHP požadují placenou službu. Aplikace proto nemá nastavení klíče ani síťové oprávnění pro cloudové požadavky. Zdrojový adaptér z předchozího projektu se kompiluje výhradně ve zdrojové sadě jednotkových testů. Neposkytuje žádný běžící cloudový konektor a běžný build jej do APK nebalí.

## Audit a ověření

- [Všech 100 modulů a jejich stavy](docs/MODULY.md)
- [Omezení Androidu a známé problémy](docs/OMEZENI.md)
- [Provedené testy](docs/OVERENI.md)
