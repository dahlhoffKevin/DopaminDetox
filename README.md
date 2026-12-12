# DopaminDetox

Eine kleine Android-App, die mir hilft, den Reflex-Griff zu Social Media und
Porn-Seiten zu unterbrechen. Kein Play-Store-Produkt — sideload-only, nur für
mein eigenes Gerät.

> Das vollständige Konzept lebt in **[DESIGN.md](./DESIGN.md)** — Vision,
> Designsprache, Architektur, Phasen-Roadmap. Diese README beschreibt nur, wie
> man das Projekt zum ersten Mal aufmacht und auf dem Telefon zum Laufen
> bringt.

---

## Aktueller Stand: Phase 1 (Skelett)

Phase 1 ist das absolute Minimum, das sich in der Hand bereits richtig anfühlt:

- **Multi-Module-Gradle-Setup** mit `build-logic`-Convention-Plugins
- **Design-System** in `core-ui` — Farben, Typografie, Spacing, Shapes, Motion
- **AccessibilityService** (`AppMonitorService`), der erkennt, welche App
  gerade in den Vordergrund kommt
- **ShieldActivity** — Vollbild-Overlay, das sich über jede geblockte App legt
- **Mathe-Challenge (Medium)** — zwei zweistellige Zahlen multiplizieren,
  Custom-NumPad, leichte Shake-Animation bei falscher Antwort
- **AccessGrantStore** — gewährt nach Lösen einen 5-Minuten-Grant, danach
  greift das Shield wieder

Was Phase 1 **noch nicht** kann (kommt in Phase 2+, siehe DESIGN.md §15):
keine DataStore-/Room-Persistenz, keine Settings-UI, keine Blocklist-Editor,
kein Sleep Mode, keine Notifications, keine DNS-Filterung.

---

## Voraussetzungen

| Tool             | Version                                              |
| ---------------- | ---------------------------------------------------- |
| Android Studio   | Iguana (2023.2.1) oder neuer — Koala/Ladybug empfohlen |
| JDK              | 17 (Android Studio bringt das mit)                   |
| Android-Gerät    | API 31+ (Android 12), USB-Debugging aktiviert        |

Die Tool-Versionen werden vom Wrapper bzw. von der `gradle/libs.versions.toml`
fixiert — du musst nichts manuell installieren außer Android Studio selbst.

---

## Erstes Setup

### 1. Projekt öffnen

Android Studio → **File → Open** → den Ordner `DopaminDetox` auswählen.

> **Wichtig:** Die `gradle-wrapper.jar` ist absichtlich **nicht** im Repo
> mit eingecheckt (Binär-Artefakt). Beim ersten Sync wird Android Studio den
> Wrapper automatisch nachgenerieren. Falls Studio motzt:
>
> ```bash
> # Aus einer beliebigen Gradle-Installation, einmalig:
> gradle wrapper --gradle-version 8.9
> ```

Beim ersten Sync lädt Gradle die AGP, Compose-BOM, Hilt, KSP — das dauert
einmalig 3-5 Minuten.

### 2. Auf Gerät installieren

USB-Kabel rein, USB-Debugging an. In Android Studio:

- Run-Configuration **app** ist vorausgewählt
- Build-Variante: **debug** (für persönliches Sideloading reicht das)
- ▶ klicken

Die App wird als `com.dopamindetox.app.debug` installiert (Suffix `.debug`,
damit man parallel Release-Builds testen kann).

### 3. Berechtigungen manuell freischalten

Die zwei kritischen Permissions kann Android-Policy nicht per App-Dialog
freigeben — der User muss sie aktiv in den System-Settings setzen. Die App
führt von der Startseite (Phase-1-Home) dorthin:

1. **Bedienungshilfen / Accessibility**
   - In der App: *"Accessibility erlauben"* tippen
   - System-Settings öffnen → **DopaminDetox** auswählen → einschalten
   - Bestätigungs-Dialog mit *"Erlauben"* bestätigen
2. **Über anderen Apps anzeigen / Overlay**
   - In der App: *"Overlay erlauben"* tippen
   - **DopaminDetox** → Toggle einschalten

Beide Permissions sind nötig, damit das Shield über die gerade geöffnete App
gelegt werden kann.

### 4. Testen

Phase 1 hat eine **fest verdrahtete Blocklist** (in
`feature-blocking/Blocklist.kt`). Wer sie sehen will:

```
com.instagram.android, com.instagram.lite,
com.zhiliaoapp.musically (TikTok), com.ss.android.ugc.trill,
com.reddit.frontpage, com.google.android.youtube,
com.twitter.android, com.snapchat.android,
com.facebook.katana, com.facebook.lite,
com.pinterest, com.linkedin.android
```

Test-Lauf:

1. Eine geblockte App öffnen (z.B. Instagram)
2. **Sofort** sollte das Shield erscheinen: *"Kurze Pause."*
3. Rechenaufgabe lösen → man landet zurück in der App, hat 5 Minuten Ruhe
4. Statt rechnen: **"Schließen"** unten → man landet auf dem Home-Screen

Falls das Shield **nicht** erscheint:
- Sind beide Permissions wirklich an? (System-Settings checken)
- Logcat-Filter auf `AppMonitorService` setzen — der Service loggt jeden
  Window-State-Change
- Manche Hersteller (Xiaomi, OPPO, Samsung) töten Accessibility-Services
  aggressiv. Für mich (Pixel): unproblematisch. Falls anderes Gerät: die App
  in den Akku-Optimierungs-Whitelist nehmen.

---

## Projekt-Struktur

```
DopaminDetox/
├── DESIGN.md                          # Konzept-Doc, Source of Truth
├── settings.gradle.kts                # Module-Includes, Repos, Feature-Previews
├── build.gradle.kts                   # Root-Build (mostly leer, alles über Convention-Plugins)
├── gradle/
│   └── libs.versions.toml             # Version Catalog — einzige Stelle für Versionen
├── build-logic/                       # Convention-Plugins (Application/Library/Compose/Hilt)
├── app/                               # Aggregator-Modul mit MainActivity + Hilt-Root
├── core/
│   └── core-ui/                       # Design-Tokens & DopaminDetoxTheme
└── feature/
    └── feature-blocking/              # AccessibilityService, ShieldActivity, MathChallenge
```

Architektur-Prinzipien:

- **Modul-Abhängigkeiten**: `app` → `feature-*` → `core-*`. Kein
  Feature-zu-Feature-Hop.
- **Typesafe Project Accessors**: in Build-Files steht z.B.
  `projects.core.coreUi` statt `project(":core:core-ui")`.
- **Version Catalog**: alle Versionen + Bundles in `libs.versions.toml`.
- **Convention-Plugins** (à la NowInAndroid): jedes Modul wählt seinen
  "Plugin-Stack" aus, statt 50 Zeilen Boilerplate zu duplizieren.

---

## Nächste Schritte (Phase 2, siehe DESIGN.md §15)

- DataStore + Room als Persistenz-Schicht
- Settings-UI (Blocklist-Editor, Schwierigkeit, Sleep Mode)
- Journal Mode View
- SleepModeController mit 22:00-06:00 als Default
- Erste Notifications

Phase-2-Branches starten ab dem `phase-1-skeleton`-Tag.

---

## Lizenz / Hinweise

Privates Projekt, keine offizielle Lizenz. Wenn du das hier durch Zufall
liest und ähnliches bauen willst — gerne forken, ich freu mich.
