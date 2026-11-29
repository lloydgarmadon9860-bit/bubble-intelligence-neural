# Audit 100 modulů

Všechny moduly jsou v registračním souboru aplikace. Stav Implemented označuje připojenou funkci. Tested vyžaduje konkrétní cílený test. In Development označuje funkční podmnožinu. Blocked má doloženou překážku.

## Hlavní jádra

| Jádro | Rozsah v tomto sestavení |
|---|---|
| Live Core | Místní diktování a TTS. Gemini Live je blokované. |
| Vision Core | Souhlas pro snímek obrazovky, výřez, živý náhled kamery a latinkové OCR. |
| Island Core | Překryv, média, navigační šipka a časovač. |
| Memory Core | Šifrované poznámky, timeline, hledání, export a duplicity. |
| Action Core | Potvrzené ruční plány, lokální kroky a kalendářový návrh. |
| Search Core | Hledání v poznámkách, úkolech a webové hledání rozpoznaného textu. |
| Emotion Core | Vizuální reakce na činnost a energii mikrofonu. Rozpoznávání emocí chybí. |
| Proactive Core | Volitelné oznámení po skončení časovače. Kontextové rutiny chybí. |

## Funkce a stav

| # | Modul | Stav | Rozsah |
|---:|---|---|---|
| 1 | Hybrid Avatar | Implemented | Procedurální 2.5D orb, gradace podle skutečných stavů a energie mikrofonu. |
| 2 | Fluid UI 3.0 | Implemented | Nativní Compose a přechody orbu, Edge a studií. |
| 3 | Particle Engine | Implemented | Projekce částic z rotující koule s množstvím podle režimu kvality. |
| 4 | Neural Edge | Implemented | Obvodový Fluid, Electric, Particles nebo Hybrid efekt v bezpečné oblasti aplikace. |
| 5 | Morph Engine | In Development | Přechod animace pro navigaci a energii, část požadovaných režimů chybí. |
| 6 | Liquid Glass | Implemented | Průhledné panely s nastavitelným krytím. |
| 7 | Neural Haptics | Implemented | Odezva orbu na dotyk a ovládání Islandu. |
| 8 | Spatial Sound | Planned | Prostorové zvukové rozhraní chybí. |
| 9 | Theme Studio | Implemented | Světlé a tmavé schéma, krytí a intenzita neonu. |
| 10 | Adaptive Animation | Implemented | Skutečná obnovovací frekvence, omezení pohybu a nižší kvalita při tepelném omezení. |
| 11 | Gemini Live | Blocked | Podmínky Gemini Developer API, věková hranice a placená služba v EHP. |
| 12 | Audio Streaming | Blocked | Tok PCM do Gemini Live není součástí APK. |
| 13 | Voice Activation | In Development | Povolení mikrofonu po klepnutí. V aktivním diktování rozpoznává předponu Hey Bubble. |
| 14 | Voice Studio | Implemented | Sedm profilů místní Android TTS. Mapování na Gemini hlasy je blokované. |
| 15 | Speech Recognition | Implemented | Android rozpoznávání v zařízení, čeština nebo angličtina podle nainstalovaných balíčků. |
| 16 | Voice Interruption | In Development | Místní TTS lze zastavit. Přerušení Gemini během mluvení je blokované. |
| 17 | Emotion Expression | In Development | Grafika reaguje na zvuk a pracovní stav. Výrazy emocí chybí. |
| 18 | Live Translator | Blocked | Chybí průběžný překlad v hlasové relaci Gemini Live. |
| 19 | Multilingual Engine | Implemented | České a anglické rozhraní a volba jazyka pro systémové hlasové balíčky. |
| 20 | Noise Reduction | Planned | Vlastní měření potlačení šumu a ozvěny chybí. |
| 21 | Live Camera | Implemented | CameraX náhled, rozpoznání textu ze snímku, ruční start a stop. |
| 22 | Screen Sharing | In Development | MediaProjection pořídí jeden výslovně odsouhlasený snímek. Živý stream je blokovaný. |
| 23 | Circle to Search | In Development | Systémový snímek, ruční výřez, lokální OCR a předání textu do vyhledávače. Analýza Gemini chybí. |
| 24 | Object Recognition | Blocked | Požadované multimodální rozpoznávání přes Gemini je blokované. |
| 25 | OCR Engine | Implemented | ML Kit model zabalený přímo v APK, latinka, obrazovka a kamera. |
| 26 | Spatial Vision | Planned | Porozumění hloubce a prostoru chybí. |
| 27 | Image Analysis | In Development | Výřez, průměrná barva a text. Multimodální rozbor Gemini je blokovaný. |
| 28 | Visual Translation | Planned | Překlad rozpoznaného textu uvnitř aplikace chybí. |
| 29 | Screen Context | In Development | Jednorázová oblast z obrazovky je dostupná pro OCR. AI kontext chybí. |
| 30 | Visual Search | In Development | Vyhledání OCR textu v externím prohlížeči. Vyhledání podle obrázku chybí. |
| 31 | Bubble Island | Implemented | Interaktivní systémový překryv se stavem časovače, médií a baterie. |
| 32 | Orb Navigation | Implemented | Šipka a dostupná vzdálenost přímo uvnitř orbu podle oznámení navigace. |
| 33 | Media Activity | Implemented | Povolené přehrávání prostřednictvím Android MediaSession. |
| 34 | Lock Intelligence | Planned | Spuštění asistenta za zámkem je vypnuté. Chybí vlastní rozhraní zamknuté obrazovky. |
| 35 | Fold Intelligence | In Development | Adaptivní dvoupanelový layout. Rozpoznání pantu a test fyzického skládacího zařízení chybí. |
| 36 | Universal Overlay | Implemented | Překryv Bubble Island vyžaduje systémové povolení. |
| 37 | Neural Widgets | Implemented | Widget domovské obrazovky otevře Bubble. |
| 38 | Notification Intelligence | Implemented | Oznámení navigačních a mediálních aplikací se čtou jen pro povolené funkce Islandu. |
| 39 | Gesture Engine | Implemented | Klepnutí a podržení v Islandu, dotyk orbu a gesto výběru v Bubble Circle. |
| 40 | System Assistant | Implemented | Android RoleManager a VoiceInteractionService pro systémové spuštění Bubble. |
| 41 | Semantic Memory | Planned | Vyhledávání podle významu a vektorový index chybí. |
| 42 | Graph Memory | Planned | Trvalý graf vztahů mezi vzpomínkami chybí. |
| 43 | Project Memory | Planned | Oddělené projekty a projektový kontext chybí. |
| 44 | Dream Memory | In Development | Ruční detekce a potvrzené odstranění textových duplicit. Shrnutí a sémantické propojení chybí. |
| 45 | Memory Timeline | Implemented | Poznámky se zobrazují chronologicky podle poslední úpravy. |
| 46 | Memory Search | Implemented | Lokální hledání podle textu v šifrovaných poznámkách. |
| 47 | Memory Compression | In Development | Potvrzené odstranění normalizovaných duplicit. Shrnutí obsahu chybí. |
| 48 | Personality Studio | Planned | Samostatné styly AI osobnosti chybí. |
| 49 | Preference Engine | Implemented | Lokální trvalé volby jazyka, grafiky, Islandu, hlasu a paměti. |
| 50 | Context Engine | In Development | Místní relace, časovač a viditelné stavy. Propojení s AI kontextem chybí. |
| 51 | Task Planner | In Development | Validuje sekvenci zadaných místních povelů. Sám neplánuje obecné úkoly. |
| 52 | Action Engine | Implemented | Vykonává potvrzené místní kroky, poznámky, časovač a poslední externí záměr. |
| 53 | Routine Engine | Implemented | Ukládá a znovu načítá šifrované ručně spouštěné sekvence. |
| 54 | Automation Studio | In Development | Editor ručních rutin. Chybí spouštěče, podmínky a plánování na pozadí. |
| 55 | App Launcher | Implemented | Vyhledávání a otevírání dostupných aplikací přes Android LauncherApps. |
| 56 | Task Monitor | Implemented | Průběh, výsledek a zastavení zbývajících kroků plánu. |
| 57 | Action Confirmation | Implemented | Kontrola celého plánu před startem. Kalendář vyžaduje potvrzení ve své aplikaci. |
| 58 | Proactive Engine | In Development | Volitelné oznámení při skončení časovače. Kontextový plánovač chybí. |
| 59 | Ambient Intelligence | Planned | Trvalé sledování okolí aplikace nepoužívá a tento modul není implementovaný. |
| 60 | Calendar Integration | In Development | Otevře editovatelný návrh události oficiálním Android Intentem. Nečte kalendář. |
| 61 | AI Workspace | In Development | Lokální seznam úkolů a oddělená paměť. AI zpracování pracovního prostoru chybí. |
| 62 | Project Manager | In Development | Úkoly mají stav a uložení. Chybí skupiny projektů a metadata. |
| 63 | Conversation History | In Development | Krátká historie místních příkazů v paměti běžící aplikace. |
| 64 | File Manager | In Development | Systémový výběr snímku a export souboru. Vlastní správce složek chybí. |
| 65 | Document Analysis | In Development | Lokální čtení TXT a OCR stránky PDF. Souhrn a kontextové otázky chybí. |
| 66 | Notes | Implemented | Vytváření, úprava, export a smazání šifrovaných poznámek. |
| 67 | Export Center | In Development | Export poznámek do textu a výřezů do PNG. Jednotné centrum chybí. |
| 68 | Workspace Search | In Development | Hledání úkolů a poznámek. Jednotný index pracovních typů chybí. |
| 69 | Session Manager | In Development | Běžící relaci místních příkazů lze vymazat. Správa více relací chybí. |
| 70 | Bubble Connect | Planned | Vzdálené připojení není implementováno. |
| 71 | Gemini Connector | Blocked | APK nepoužívá Gemini API. Platí věkové a regionální podmínky služby. |
| 72 | Model Selector | Blocked | V uživatelské aplikaci není k dispozici výběr modelu Gemini. |
| 73 | Live Session Manager | Blocked | Gemini Live relace jsou blokované. |
| 74 | Context Router | In Development | Místní textové povely, výběr obrazu a akce jsou dostupné odděleně. |
| 75 | Tool Calling | Blocked | Volání nástrojů z Gemini není k dispozici. Místní plán používá povolené příkazy. |
| 76 | Response Streaming | Blocked | Stream modelových odpovědí není součástí APK. |
| 77 | Token Monitor | Blocked | Služba Gemini a její metriky spotřeby nejsou dostupné. |
| 78 | Connection Recovery | Blocked | Obnova cloudové relace není použitelná bez Gemini Live. |
| 79 | Offline Commands | Implemented | Čas, datum, výpočet a časovač běží přímo v aplikaci. |
| 80 | Local Cache | In Development | Aktivní snímek a relace jsou dočasné. Chybí spravovaná cache odpovědí. |
| 81 | Privacy Center | Implemented | Přehled ovládání, správa oprávnění, zastavení snímání a smazání dat. |
| 82 | Permission Manager | Implemented | Vyžádání mikrofonu, kamery, snímání a překryvu až při použití. |
| 83 | Memory Editor | Implemented | Tvorba, úprava a mazání jednotlivých šifrovaných poznámek. |
| 84 | Secure Storage | Implemented | Android Keystore a AES-GCM pro poznámky a rutiny. API klíč aplikace nepřijímá. |
| 85 | Temporary Chat | In Development | Dočasná relace místních příkazů. Chat s cloudovým modelem je blokovaný. |
| 86 | Data Export | Implemented | Uživatel ručně exportuje poznámky nebo výřez přes Android výběr cíle. |
| 87 | Data Deletion | Implemented | Mazání poznámek, rutin, snímku a relace. Potvrzený reset smaže interní data Bubble. |
| 88 | Activity Audit | In Development | Viditelný průběh místních akcí. Trvalý audit chybí. |
| 89 | Microphone Control | Implemented | Viditelné diktování, zastavení a ukončení při opuštění aplikace. |
| 90 | Screen Capture Control | Implemented | Souhlas MediaProjection, zastavení, upozornění a automatický konec po jediném snímku. |
| 91 | Developer Studio | In Development | Bubble Lab poskytuje registr a systémová měření. Další vývojářské funkce chybí. |
| 92 | Performance Engine | Implemented | Čtyři režimy kreslení a automatické omezení pro úsporný režim a teplotu. |
| 93 | RAM Monitor | Implemented | Čtení PSS procesu přes Android Debug. |
| 94 | Adaptive FPS | Implemented | 30 až 120 podle režimu a displeje, měření skutečných vykreslení orbu. |
| 95 | Battery Optimization | Implemented | Úsporný režim, omezení vlivu animace a ukončení neviditelných callbacků. |
| 96 | Thermal Monitor | Implemented | Stupeň tepelného omezení přímo ze systému Android 10 a novějšího. |
| 97 | Crash Recovery | In Development | Trvalé poznámky, úkoly, rutiny a nastavení lze načíst po restartu. Obnova relace chybí. |
| 98 | Module Manager | Implemented | Úplný 100položkový registr v Bubble Lab s vyhledáváním a detailem. |
| 99 | Diagnostic Console | In Development | Měřené FPS orbu, PSS RAM, CPU a tepelné omezení. Chybí konzola událostí. |
| 100 | Update Center | In Development | Informace o verzi a otevření vydání GitHub v prohlížeči. Automatická kontrola chybí. |
