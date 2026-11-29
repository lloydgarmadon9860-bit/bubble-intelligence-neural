# Ověření Neural Edition 0.1

| Kontrola | Výsledek |
|---|---|
| Debug APK | Sestaveno v cloudovém prostředí s JDK 17, SDK 35 a Gradle 8.7. |
| Android test APK | Sestaveno. Instrumentace pokrývá výřez a průměrnou barvu, OCR, šifrované poznámky a systémový Island. |
| Jednotkové testy | 13 prošlo, 0 selhalo. Jazykové povely včetně předpony Hey Bubble, kalkulačka, plán akcí a navigační parser. Tři testy starého adaptéru kontrolují lokální logiku s dodanými daty a nevolají Gemini. |
| Android Lint | 0 chyb, 5 upozornění. Zahrnují záložní rozměr výřezu Islandu, velikost widgetu ve starších systémech a průhledné pozadí. |
| Podepsání | APK Signature Scheme v2 ověřen. Balíček má minSdk 26 a targetSdk 35. Zahrnuje ARM64, ARMv7, x86 a x86-64. |
| Soukromí | Manifest APK neobsahuje oprávnění INTERNET. Rozpoznávání latinky je součástí balíčku. |
| Registr | 100 unikátních modulů v souvislé řadě. Jména a stavy v aplikaci odpovídají auditu ve zdrojích. |
| Přístrojové testy | První softwarový emulátor dokončil boot a následně byl ukončen prostředím před instalací. Výsledky dalšího pokusu mohou být uvedeny samostatně v poznámkách vydání. |
| Gemini / Gemini Live | Bez živého testu a bez aktivní integrace v APK. |
| Fyzický Android telefon | Přístrojový test kamery, snímání, hlasu, překryvu a výchozí role na fyzickém telefonu nebyl k dispozici. |

SHA-256 vydávaného APK

```
adb475418d96ae938e10272132ba75fe2213770f3450a8c85968636f8ab8de07
```
