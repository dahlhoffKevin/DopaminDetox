# DopaminDetox — Design Document

> **Status**: Konzept-Phase, lebendes Dokument
> **Letzte Änderung**: 2026-05-17
> **Zielplattform**: Android 12+ (API 31+), persönlicher Sideload
> **Sprache**: Kotlin, Jetpack Compose, Material 3 Expressive

> **Neuausrichtung (Dezember 2026):** Die App ist jetzt ein reiner
> **Inhaltsfilter** mit Device-Owner-Absicherung und Notfallcodes für eine
> Vertrauensperson. App-Sperre, Challenges, Sleep Mode, Journal, Statistik
> und der Cooldown-/Passphrase-Mechanismus sind entfernt; das App-Blocking
> übernimmt Brick. Aktueller Stand, Sicherheitsmodell und Einrichtung stehen
> in der **README**. Gültig bleiben aus diesem Dokument vor allem §2
> (Tonalität), §3 (Design-System) und §6.4 (DNS-Filter). Die übrigen
> Abschnitte sind historisch.

Dieses Dokument ist die *Source of Truth* für die Architektur, Design-Sprache und Bauphasen der App. Es ist bewusst detailliert geschrieben, damit ich es in Teilen an KI-Coding-Modelle füttern kann, ohne dass die Kohärenz zwischen den Modulen leidet.

---

## 1. Vision & Zweck

**Das Problem.** Soziale Medien und Adult-Content sind so designt, dass der Pfad vom Impuls zur Belohnung minimal ist. Willenskraft verliert gegen Design. Wer das Verhalten ändern will, muss das *Design* ändern, nicht die Person.

**Die These.** Wenn ich zwischen Impuls und Konsum eine kleine, gut platzierte Friktion einbaue, sinkt die Häufigkeit drastisch — und die Übrigbleibenden werden bewusste Entscheidungen, keine Zuckungen. Eine Matheaufgabe vor Instagram zwingt das präfrontale Hirn ins Spiel. Drei Sekunden Atmen reicht oft, um den Impuls verfliegen zu lassen.

**Das Versprechen der App.** Du musst dich nicht *ändern*. Du musst dich nur *im richtigen Moment einmal kurz bremsen lassen* — von dir selbst, durch ein Werkzeug, das du nüchtern gebaut hast.

**Nicht das Ziel.** Keine Gamifizierung. Keine Streaks im Sinne von Belohnungsschleifen. Keine "Punkte". Kein moralischer Zeigefinger. Keine Quantified-Self-Wand voller Zahlen. Die App ist kein Statussymbol, sondern ein Werkzeug.

---

## 2. Persönlichkeit & Tone

Die App soll sich anfühlen wie ein **stiller, weiser Freund am Türrahmen** — nicht wie ein Wachhund.

- **Ruhig, nicht streng.** Niemals "STOPP", "VERBOTEN", "DU HAST X MAL VERSAGT".
- **Mitfühlend, nicht moralisch.** Keine Bewertung der Nutzung, nur Reibung.
- **Direkt, nicht süßlich.** Kein Wellness-Sprech ("Du schaffst das! ✨"). Klar und respektvoll.
- **Knapp, nicht geschwätzig.** Die App spricht selten, dann aber präzise.
- **"Du", niemals "Sie".**

**Copy-Beispiele (gut vs. schlecht):**

| Moment | Gut | Schlecht |
|---|---|---|
| Shield erscheint | "Kurze Pause. Was suchst du gerade?" | "STOPP! Du hast schon X Minuten verschwendet!" |
| Challenge gelöst | "Okay. 5 Minuten gehören dir." | "Glückwunsch! Level 1 freigeschaltet!" |
| Challenge abgebrochen | "Bis später." | "Tipp: Du hättest es geschafft." |
| Cooldown gesetzt | "Diese Änderung wirkt morgen um 18:23. Genug Zeit, um sie zu überdenken." | "Änderung gesperrt für 24h!" |
| Onboarding-Schluss | "Wir sehen uns, wenn du mich brauchst." | "Los geht's mit deinem Detox-Journey!" |

---

## 3. Design-System

Das visuelle Vokabular der App. Alles in diesem Abschnitt soll als **Design-Token** im Code abgelegt werden (`ui/theme/Tokens.kt`), damit jede Komponente daraus zieht.

### 3.1 Philosophie

- **Dark-first.** Hellmodus wird *nicht* implementiert. Die App ist primär abends und in Rückfall-Momenten relevant — da ist Dunkelheit angenehmer und OLED-freundlicher.
- **Flach, nicht skeuomorph.** Keine Schatten, keine Materialeffekte. Tiefe entsteht durch Farbe, nicht durch Blur.
- **Großzügig, nicht dicht.** Whitespace ist eine Botschaft: "Hier ist Raum zum Atmen."
- **Konsequent, nicht überraschend.** Wenig Komponenten, oft wiederverwendet. Keine "Wow"-Momente, die ablenken.
- **Editorial, nicht App-y.** Inspiration eher *Are.na*, *Linear*, *Geist*, *Things 3* — weniger *Material You* Default.

### 3.2 Farbpalette — "Twilight & Ember"

Alle Werte sind hexadezimal, dunkel-orientiert. Pure Schwarz/Weiß werden vermieden, weil sie klinisch wirken.

**Hintergründe (von dunkel nach hell):**

```
--bg-base          #0B0C0F   /* App-Hintergrund, Shield */
--bg-elevated      #14161B   /* Karten, Sheets, Listen-Items */
--bg-surface       #1C1F26   /* Inputs, Buttons, Chips */
--bg-overlay       rgba(8, 9, 11, 0.85)  /* Modal-Scrim */
```

**Rahmen & Trennlinien:**

```
--border-subtle    #25282F   /* Default, kaum sichtbar */
--border-emphasis  #3B3F48   /* Inputs im Fokus, aktive States */
```

**Text:**

```
--text-primary     #F2EFEA   /* Warm-Off-White, niemals #FFF */
--text-secondary   #A19C94
--text-tertiary    #6B665F
--text-disabled    #3A3833
```

**Akzente — sparsam einsetzen:**

```
--accent-ember        #E89070   /* Primärer CTA, Markenfarbe */
--accent-ember-soft   rgba(232, 144, 112, 0.12)   /* Hover, Badges, Highlights */
--accent-sage         #8FB39B   /* Erfolg, ruhige Bestätigung */
--accent-sage-soft    rgba(143, 179, 155, 0.10)
--accent-deep         #5870A8   /* Information, Cooldown-Pending */
```

**Bewusst NICHT in der Palette:**

- Pure Rot (#FF0000-Spektrum) — triggert Angst und Verbotsgefühl
- Bright Yellow / Neon — überstimulierend
- Pure Weiß — klinisch, harsh
- Grün im Erfolgs-Spektrum — wirkt belohnend, wir vermeiden Reward-Schleifen

### 3.3 Typografie

Drei Schriften, jede mit klarer Rolle:

| Familie | Rolle | Lizenz |
|---|---|---|
| **Inter Variable** | UI-Standard, Body, Labels | OFL |
| **Fraunces Variable** | Display, rituelle Momente (Shield, Onboarding) | OFL |
| **Geist Mono** | Mathe-Aufgaben, Zahlen, Code | OFL |

Fraunces ist eine moderne, leicht warme Serif mit charakteristischen Terminals. Sie kommt nur an *bewussten* Stellen zum Einsatz und gibt dem Shield seinen rituellen Charakter — als würde man von einer Sans-Serif-App in einen Andachtsraum wechseln.

**Skala (in `sp`, sortiert von groß nach klein):**

| Token | Größe | Weight | Tracking | Schrift | Verwendung |
|---|---|---|---|---|---|
| `display-l` | 56sp | 500 | -0.02em | Fraunces | Shield-Headline, Onboarding |
| `display` | 44sp | 500 | -0.015em | Fraunces | Hero-Zahlen im Dashboard |
| `headline` | 28sp | 500 | -0.01em | Inter | Screen-Titel |
| `title` | 20sp | 500 | 0 | Inter | Karten-Titel |
| `body-l` | 17sp | 400 | 0 | Inter | Lesefluss, Beschreibungen |
| `body` | 15sp | 400 | 0 | Inter | Standard-Text |
| `label` | 13sp | 500 | 0.04em | Inter | Buttons, Form-Labels |
| `caption` | 12sp | 400 | 0.02em | Inter | Metadaten, Hilfetexte |
| `math` | 44sp | 500 | -0.01em | Geist Mono | Matheaufgabe im Shield |

### 3.4 Spacing-Skala

Basis 4dp, ausgewählte Stufen:

```
xs    4dp     /* zwischen Icon und Label */
sm    8dp     /* zwischen verwandten Elementen */
md    12dp
lg    16dp    /* Standard zwischen unabhängigen Elementen */
xl    24dp    /* Innen-Padding von Karten */
2xl   32dp    /* Vertikale Trennung von Sektionen */
3xl   48dp    /* Großzügige Atemräume */
4xl   64dp    /* Onboarding, Shield */
5xl   96dp    /* Hero-Bereiche */
```

**Faustregel.** Wenn es eng aussieht, ist es zu eng. Lieber 8dp mehr als 4dp weniger.

### 3.5 Radii (Eckenradien)

```
radius-xs    6dp    /* Chips, Tags */
radius-sm    12dp   /* Kleine Karten, Inputs */
radius-md    16dp   /* Default, Standard-Karten */
radius-lg    24dp   /* Große Karten, Bottom-Sheets */
radius-xl    32dp   /* Modal-Sheets oben */
radius-pill  9999dp /* CTAs, große Buttons */
```

Keine sharp corners (0dp) außer in Mono-Blöcken (z.B. Mathe-Eingabe).

### 3.6 Motion — Spring Physics

Material 3 Expressive Spring-Physik durchgehend. Keine `tween`-Animationen außer für Farbübergänge.

| Token | Stiffness | Damping | Verwendung |
|---|---|---|---|
| `motion-quick` | 600 | 35 | Tap-Feedback, kleine UI-Reaktionen |
| `motion-standard` | 380 | 30 | Default für alles |
| `motion-emphasized` | 260 | 24 | Shield-Reveal, große Übergänge |
| `motion-ritual` | 180 | 22 | Atemübung, Onboarding-Reveals |

**Choreographie-Regeln:**

- Shield erscheint mit `motion-emphasized` + leichtem Overshoot.
- Bottom-Sheets nutzen `motion-standard`.
- Buttons reagieren mit `motion-quick` auf Press.
- Atemkreis pulsiert mit `motion-ritual` (4s ein, 4s aus).
- Niemals zwei große Animationen gleichzeitig — eine nach der anderen.

### 3.7 Haptik

Großzügig, aber niemals nervig. Compose `HapticFeedback`:

| Trigger | Typ |
|---|---|
| Button-Press | `LightImpact` |
| Slider-Tick | `Selection` (sehr leicht) |
| Challenge gelöst | `MediumImpact` |
| Challenge abgebrochen | `SoftWarning` (zwei kurze Ticks) |
| Cooldown gesetzt | `HeavyImpact` (einmaliger, fühlbarer Thud) |
| Atemübung — Einatmen-Start | `LightImpact` |
| Atemübung — Ausatmen-Start | `Selection` |

### 3.8 Icons

**Phosphor Icons** als primäre Bibliothek (klare Linien, modern, hat Android-Export). Fallback: Lucide.

- Stroke-Weight: `regular` (1.5dp)
- Größen: 20dp (in Body), 24dp (Nav, Buttons), 28dp (Header-Aktionen), 48dp (Hero/Onboarding)
- Farbe: erbt von Text-Token

### 3.9 Shape Language

- Soft rounded corners überall, niemals scharfe Ecken außer Mono-Bereiche.
- **Asymmetrie ist erlaubt**: leicht versetzte Karten, unterschiedliche Ausrichtungen in einem Screen — bewusst, nicht chaotisch.
- **Kein Skeumorphismus, kein Glasmorphismus.** Flache Flächen, klare Kanten.
- **Subtle Grain**: optional ein 1-2% Opacity-Noise-Layer auf `--bg-base` für taktile Tiefe. Generiert einmal als SVG-Pattern, statisch.

### 3.10 Bewegte Hintergründe (nur Shield)

Das Shield ist der wichtigste Moment der App. Hintergrund ist nicht statisch:

- Sehr subtiler radialer Verlauf von `--bg-base` zu einem leicht warmeren Ton in der Mitte (`#15131A` mit Ember-Stich, ~5% Opacity).
- Langsame Pulsation in `motion-ritual`-Tempo.
- Optional: bei mehrmaligem Trigger eines Tages wird der Hintergrund minimal kühler — eine zarte visuelle Erinnerung, ohne den Nutzer zu beschämen.

---

## 4. Tech Stack

| Schicht | Technologie | Begründung |
|---|---|---|
| Sprache | Kotlin 2.0+ | Standard für Android, beste KI-Unterstützung |
| UI | Jetpack Compose | Deklarativ, modernes Idiom |
| Design-System | Material 3 Expressive | Aktuellste M3-Iteration, gute Defaults |
| DI | Hilt | Standard, KI versteht es gut |
| Persistenz (DB) | Room | Strukturierte Daten (Stats, Pending Changes) |
| Persistenz (Settings) | DataStore | Reaktive Einstellungen |
| Persistenz (Lock-State) | EncryptedSharedPreferences + Android KeyStore | Verschlüsselt, schwer zu manipulieren |
| Async | Coroutines + Flow | Standard, gut KI-lesbar |
| Build | Gradle Kotlin DSL + Version Catalog | Modern, übersichtlich |
| Min SDK | 31 (Android 12) | Compose-Performance, moderne APIs |
| Target SDK | 34 oder höher | Aktuell halten |
| Kompilier-Mode | R8 mit minify, debug-signed (kein Play Store) | Persönlich-Sideload-Build |

---

## 5. Modul-Architektur

Multi-Module-Setup, damit die KI klare Grenzen hat und Module unabhängig verstanden werden können.

```
DopaminDetox/
├── app/                           # App-Entry, Navigation, DI-Root
│
├── core/
│   ├── core-ui/                   # Theme, Tokens, gemeinsame Composables
│   ├── core-data/                 # Room-DB, DataStore, Repositories
│   ├── core-domain/               # Entitäten, UseCases, Interfaces
│   └── core-common/               # Coroutines-Helper, Result-Types, Logger
│
├── feature/
│   ├── feature-onboarding/        # Erstkonfiguration, Passphrase-Setup
│   ├── feature-blocking/          # AccessibilityService, ShieldActivity
│   ├── feature-challenges/        # Challenge-Implementierungen
│   ├── feature-dns/               # VpnService, Blocklist-Sync
│   ├── feature-cooldown/          # Pending-Changes, 24h-Lock
│   ├── feature-stats/             # Dashboard, History
│   └── feature-settings/          # Settings-UI, App-Auswahl
│
└── build-logic/                   # Convention-Plugins für Gradle
```

**Abhängigkeitsregeln:**

- `app` darf alles importieren.
- `feature-*` darf `core-*` importieren, aber niemals andere `feature-*`.
- `core-data` und `core-domain` dürfen sich nur in eine Richtung kennen: `domain` definiert Interfaces, `data` implementiert sie.
- Inter-Feature-Kommunikation läuft über `core-domain`-Events oder Repository-Methoden.

---

## 6. Core-Komponenten

### 6.1 `AppMonitorService` — der Türsteher

Eine `AccessibilityService`-Subklasse. Aufgabe: bei jedem Wechsel der Foreground-App prüfen, ob das Package geblockt ist, und ggf. das Shield triggern.

**Pseudocode-Skizze:**

```kotlin
class AppMonitorService : AccessibilityService() {

    @Inject lateinit var blocklist: BlocklistRepository
    @Inject lateinit var accessGrantStore: AccessGrantStore
    @Inject lateinit var shieldDispatcher: ShieldDispatcher

    override fun onAccessibilityEvent(event: AccessibilityEvent) {
        if (event.eventType != TYPE_WINDOW_STATE_CHANGED) return
        val pkg = event.packageName?.toString() ?: return

        // Eigenes Package und Launcher ignorieren
        if (pkg == BuildConfig.APPLICATION_ID) return
        if (pkg in DEFAULT_LAUNCHER_PACKAGES) return

        // System-Settings-Detektion (siehe Bypass-Resistenz)
        if (pkg in PROTECTED_SETTINGS_PACKAGES) {
            shieldDispatcher.dispatchSettingsGuard()
            return
        }

        // Eigentliche Block-Logik
        if (blocklist.isBlocked(pkg) && !accessGrantStore.hasActiveGrant(pkg)) {
            shieldDispatcher.dispatchShield(pkg)
        }
    }

    override fun onInterrupt() {}
}
```

**Wichtig.** Der Service muss in der `AccessibilityServiceInfo` exakte Event-Typen und Packages deklarieren — sonst wird er ineffizient und Android drosselt ihn. Wir filtern via `packageNames`-Whitelist auf die geblockten Apps + die Settings-Pakete.

### 6.2 `ShieldActivity` — das Tor

Eine `Activity` mit folgenden Eigenschaften:

- `android:theme="@style/Theme.DopaminDetox.Shield"` (fullscreen, kein Title-Bar)
- `android:launchMode="singleInstance"`
- `android:excludeFromRecents="true"` (taucht nicht im App-Switcher auf)
- `android:showWhenLocked="true"` (auch auf Lockscreen)
- `android:turnScreenOn="false"` (kein Stalking)

Empfängt das blockierte Package per Intent-Extra, lädt die passende Challenge vom `ChallengeEngine`, zeigt UI. Bei Erfolg → `AccessGrantStore.grant(pkg, duration)` + `finish()`. Bei Abbruch → `startActivity(Intent(ACTION_MAIN, CATEGORY_HOME))` + `finish()`.

### 6.3 `ChallengeEngine` — die Friktion

Strategie-Pattern:

```kotlin
interface Challenge {
    val type: ChallengeType
    val difficulty: Difficulty
    @Composable fun Render(onResult: (ChallengeResult) -> Unit)
}

sealed class ChallengeResult {
    data object Success : ChallengeResult()
    data object Cancelled : ChallengeResult()
    data class Failed(val attempts: Int) : ChallengeResult()
}

class ChallengeEngine @Inject constructor(
    private val configRepo: ChallengeConfigRepository,
    private val statsRepo: StatsRepository,
    private val random: Random
) {
    fun nextChallenge(pkg: String): Challenge {
        val config = configRepo.forApp(pkg)
        val recentAttempts = statsRepo.attemptsInLast(Duration.ofHours(1), pkg)
        val difficulty = escalateDifficulty(config.baseDifficulty, recentAttempts)
        val pool = config.enabledTypes.shuffled(random)
        return when (pool.first()) {
            MATH -> MathChallenge(difficulty, random)
            BREATHING -> BreathingChallenge(difficulty)
            REFLECTION -> ReflectionChallenge(difficulty)
            WAIT -> WaitChallenge(difficulty)
        }
    }
}
```

### 6.4 `DnsVpnService` — der Web-Filter

Subklasse von `android.net.VpnService`. Bei Start:

1. Konfiguriert ein TUN-Interface mit lokaler IP (10.0.0.2/24), DNS-Server auf sich selbst (10.0.0.1).
2. Startet `DnsResolver`-Thread, der UDP-Pakete auf Port 53 abfängt.
3. Parst DNS-Anfrage, prüft Domain gegen `BlocklistRepository`.
4. Wenn geblockt → `NXDOMAIN`-Antwort. Sonst → forward an Cloudflare (`1.1.1.1`) oder DNS-over-TLS Endpoint.

**Wichtige Details:**

- Lokaler DNS-Cache mit kurzer TTL (300s) für Performance.
- Bei NXDOMAIN: Stats-Eintrag, optional dezente Notification ("Eine Domain wurde gerade blockiert").
- Service deklariert `android:foregroundServiceType="systemExempted"` (Android 14+).
- Always-On VPN Hinweis im Onboarding.

**Blocklist:**

- Initial: [StevenBlack/hosts](https://github.com/StevenBlack/hosts) Adult-only Variante (~50k Domains).
- Update-Mechanik: WorkManager-Job, wöchentlich Hash-Check, bei Änderung neu laden.
- Custom-Blocklist + Custom-Allowlist möglich.

### 6.5 `CooldownManager` — der Schutz vor dem schwachen Moment

Zentrale Komponente für Bypass-Resistenz.

**Mechanik:**

1. Jede *aufweichende* Einstellungsänderung (siehe Liste unten) wird als `PendingChange` in Room gespeichert mit `effectiveAt = now + cooldownDuration`.
2. UI zeigt: "Diese Änderung wirkt am [Datum/Uhrzeit]. Bis dahin gilt der alte Zustand."
3. Nutzer kann `PendingChange` jederzeit *abbrechen* (verschärfend → sofortig).
4. Beim `effectiveAt`-Zeitpunkt: Notification → zweite Passphrase-Bestätigung → erst dann anwenden.

**Klassifizierung der Änderungen:**

```kotlin
enum class ChangeImpact {
    HARDENING,     // sofort wirksam (mehr Apps blocken, schwerer machen)
    SOFTENING,     // 24h Cooldown + Doppel-Bestätigung
    CRITICAL       // 48h Cooldown (App ganz deaktivieren, Service stoppen)
}
```

| Änderung | Impact |
|---|---|
| App zur Blocklist hinzufügen | HARDENING |
| Schwierigkeit erhöhen | HARDENING |
| Cooldown-Dauer erhöhen | HARDENING |
| App aus Blocklist entfernen | SOFTENING |
| Schwierigkeit reduzieren | SOFTENING |
| Cooldown-Dauer reduzieren | SOFTENING |
| Whitelist-Fenster hinzufügen | SOFTENING |
| DNS-VPN deaktivieren | CRITICAL |
| AccessibilityService deaktivieren | CRITICAL |
| App-Daten löschen / Reset | CRITICAL |

### 6.6 `AccessGrantStore` — die Karenz nach erfolgreicher Challenge

Wenn der Nutzer eine Challenge löst, bekommt er für `grantDuration` (Default: 5min, konfigurierbar 1-15min) ungestörten Zugriff auf die App. `AccessGrantStore` hält das im Memory + persistiert es kurz in DataStore (für Service-Restart-Stabilität).

```kotlin
class AccessGrantStore {
    private val grants = mutableMapOf<String, Instant>()

    fun grant(pkg: String, duration: Duration) {
        grants[pkg] = Instant.now().plus(duration)
    }

    fun hasActiveGrant(pkg: String): Boolean =
        grants[pkg]?.isAfter(Instant.now()) == true

    fun revoke(pkg: String) { grants.remove(pkg) }
}
```

Grants werden bei App-Wechsel *nicht* automatisch widerrufen — sonst müsste man jedesmal neu lösen, wenn man zwischen apps wechselt. Sie laufen einfach nach `grantDuration` ab.

### 6.7 `NotificationCenter` — kontrollierte Benachrichtigungen

Die App schickt Notifications, aber konservativ und niemals zur Re-Engagement-Verstärkung. Drei Kategorien:

**Funktionale Notifications (immer an, nicht abschaltbar):**

| Trigger | Inhalt | Channel |
|---|---|---|
| Cooldown-Reminder | "Deine Änderung (App X entblocken) wird in 1h wirksam — möchtest du sie noch bestätigen oder abbrechen?" → Tap führt zu Re-Confirm-Sheet | `cooldown` (High Importance) |
| VPN getrennt | "Der Web-Filter ist nicht aktiv. Tippen zum Aktivieren." | `vpn_status` (Default) |
| AccessibilityService deaktiviert | "Der Schutz ist nicht mehr aktiv. Tippen zum Reaktivieren." | `service_status` (High) |
| Service-Restart nach Boot | (silent) | `service_status` |

**Summary-Notifications (togglebar, default an):**

| Trigger | Inhalt | Channel |
|---|---|---|
| Sonntag 18:00 — Weekly Summary | "Diese Woche: 14 Pausen genommen, 9 davon hast du nüchtern wieder geschlossen. 3 Reflexionen geschrieben." | `summary` (Low Importance) |

**Niemals gebaut:**

- "Du hast es heute schon X Mal versucht!" (Beschämung)
- "Deine 7-Tage-Streak!" (Belohnungsschleife)
- "Andere Nutzer haben heute…" (Sozialer Vergleich)
- "Vergiss nicht, deine App zu öffnen" (Re-Engagement)

**Implementation:** `NotificationManager` mit dedizierten Channels. `WorkManager` für scheduled Summary-Notifications. Channels werden in `DopaminDetoxApp.onCreate()` registriert. Sound-Default: aus. Vibrate-Default: nur bei `cooldown`-Channel.

### 6.8 `SleepModeController` — Abendhärtung

Sleep Mode adressiert eine konkrete Schwachstelle: der Konsum ist abends statistisch am höchsten, die Selbstkontrolle am niedrigsten. Statt sich da auf den Standard-Block zu verlassen, eskaliert die App in diesem Zeitfenster automatisch.

**Mechanik:**

1. `SleepModeController` ist ein Singleton, der die aktuelle Zeit gegen das konfigurierte Fenster prüft (Default: 22:00–06:00).
2. Während Sleep Mode aktiv ist, modifiziert er die `ChallengeEngine`-Auswahl:
   - Alle Difficulties werden auf `HARD` gesetzt, unabhängig von Base-Difficulty.
   - Eskalations-Schwelle halbiert (`≥2 Versuche / 1h` statt 3 → noch härter).
   - Reflection-Challenges sind doppelt so wahrscheinlich (weil sie nachts besonders gut wirken).
   - Grant-Duration ist auf 2min reduziert (statt 5min).
3. Shield-Hintergrund wechselt visuell: leicht kühlerer Ton (`#0F1015` mit zartem Blau-Stich statt warmem Ember), ein dezenter Mond-Glyph oben rechts.
4. In Settings sichtbarer Banner: "Sleep Mode aktiv bis 06:00 — Challenges sind heute Nacht härter."

**Konfiguration:**

```kotlin
data class SleepModeConfig(
    val enabled: Boolean = true,
    val startTime: LocalTime = LocalTime.of(22, 0),
    val endTime: LocalTime = LocalTime.of(6, 0)
)
```

- `startTime` früher legen oder `endTime` später legen → `HARDENING`, sofort wirksam.
- `startTime` später oder `endTime` früher → `SOFTENING`, 24h Cooldown.
- Sleep Mode komplett ausschalten → `CRITICAL`, 48h Cooldown.

**Edge-Cases:**

- Wenn das Fenster über Mitternacht geht (Standard 22→06), muss die Zeit-Logik beide Tage berücksichtigen.
- Wenn der Nutzer die Systemzeit manipuliert: wir vergleichen zusätzlich gegen `SystemClock.elapsedRealtime()`-Drift bei verdächtigen Sprüngen (>30min in 1min) und sperren in dem Fall vorsorglich.

---

## 7. Challenge-Typen

Jede Challenge hat drei Schwierigkeitsstufen: `EASY`, `MEDIUM`, `HARD`. Default per App ist `MEDIUM`, eskaliert auf `HARD` bei ≥3 Versuchen in 1h.

### 7.1 `MathChallenge`

| Schwierigkeit | Aufgabe |
|---|---|
| EASY | 2-stellige Multiplikation (z.B. `47 × 13`) |
| MEDIUM | 2-stellige Multiplikation + Addition mit 3 Operanden, oder einfache lineare Gleichung (`3x + 17 = 50`) |
| HARD | 3-stellige Multiplikation, oder Gleichung 2. Grades mit ganzzahligen Lösungen, oder *drei* MEDIUM-Aufgaben hintereinander |

- Eingabe: numerische On-Screen-Tastatur, eigene Komponente (nicht System-Keyboard, weil das ablenkt mit Vorschlägen).
- Anzeige: Geist Mono, 44sp, mittig.
- Bei Fehlversuch: ein zweiter Versuch erlaubt, dann neue Aufgabe.

### 7.2 `BreathingChallenge`

Geführte Atemübung. Visuell: ein sanft pulsierender Kreis in Ember-Akzentfarbe.

| Schwierigkeit | Dauer | Schema |
|---|---|---|
| EASY | 60s | Box-Breathing 4-4-4-4 (2 Zyklen) |
| MEDIUM | 90s | Box-Breathing 4-4-4-4 (3 Zyklen) |
| HARD | 120s | 4-7-8 Breathing (3 Zyklen) |

- Kein Skip-Button.
- Subtiles Audio optional (sanfter Ton bei Ein-/Ausatmen, defaultmäßig aus).
- Während der Übung: nur das Atem-Visual, keine Zeitanzeige (würde drängeln).

### 7.3 `ReflectionChallenge`

Texteingabe mit Mindestlänge. Frage rotiert aus einem Pool:

- "Was hoffst du gerade zu finden?"
- "Was würdest du jetzt sonst machen, wenn die App nicht zugänglich wäre?"
- "Wie fühlst du dich gerade — in einem Wort?"
- "Was war das letzte, was du *nicht* online erlebt hast?"
- "Wenn du in 10 Minuten zurückblickst — was wünschst du dir, hättest du in dieser Zeit getan?"

| Schwierigkeit | Min. Zeichen |
|---|---|
| EASY | 30 |
| MEDIUM | 60 |
| HARD | 120 |

- Eingaben werden im Journal gespeichert (Room-DB, Tabelle `reflection_entries`).
- Journal-View in den Stats erlaubt späteres Wiederlesen — kann erstaunlich nützlich sein.
- Eingaben sind privat, niemals export-fähig automatisch.

### 7.4 `WaitChallenge`

Reine Wartezeit. Wirkt simpel, ist aber überraschend effektiv.

| Schwierigkeit | Dauer |
|---|---|
| EASY | 15s |
| MEDIUM | 30s |
| HARD | 60s |

- Anzeige: nur ein langsam füllender Kreis, keine Zahlen.
- Kein Skip.
- Eskaliert besonders schnell — beim 5. Versuch in 1h: `HARD` Wait + Math kombiniert.

### 7.5 Auswahl-Logik

```
nextChallenge(pkg):
    config = configForApp(pkg)
    recentCount = attemptsInLastHour(pkg)
    difficulty = config.baseDifficulty.escalate(recentCount)

    if recentCount >= 5:
        return combined(MathChallenge(HARD), WaitChallenge(HARD))
    else:
        type = random.choice(config.enabledTypes)
        return challenge(type, difficulty)
```

---

## 8. User-Flows

### 8.1 Onboarding (einmalig, ~10 Minuten)

```
Screen 1: Begrüßung
   "DopaminDetox baut Friktion zwischen dich und Apps, die dich verlieren."
   [Weiter]

Screen 2: Berechtigung — Accessibility
   Erklärung warum, was die App damit macht (Lesen welche App vorne ist).
   [Berechtigung erteilen] → öffnet Settings, danach Auto-Detect zurück.

Screen 3: Berechtigung — Overlay
   Selbsterklärend, ein Tap.

Screen 4: Berechtigung — Battery-Optimization-Ausnahme
   "Damit Android mich nicht mitten in der Arbeit beendet."
   [Ausnahme erlauben]

Screen 5: App-Auswahl
   Liste der installierten Apps, vorausgewählt sind bekannte Social/Adult-Apps
   (Instagram, TikTok, Reddit, YouTube, X, Snapchat, Facebook, Pinterest …).
   [Weiter]

Screen 6: Challenge-Präferenzen
   Vier Karten: Mathe, Atmen, Reflexion, Warten — Default alle an.
   Schwierigkeit per Slider (EASY/MEDIUM/HARD), Default MEDIUM.
   [Weiter]

Screen 7: Cooldown-Erklärung
   Erklärung der 24h-Logik.
   Cooldown-Dauer wählbar: 12h / 24h / 48h / 72h. Default: 24h.
   [Weiter]

Screen 8: Passphrase generieren
   16-stelliger Random-String. Schöne Mono-Anzeige. Copy-Button.
   "Schreib das ab. Leg es irgendwohin, wo du nicht einfach rankommst.
    Wenn du sie verlierst, ist die App nicht mehr aufweichbar — nur
    durch Deinstallation und Datenreset."
   Checkbox: "Ich habe sie abgeschrieben."
   [Weiter]

Screen 9: DNS-VPN
   Erklärung: was das tut, dass es lokal läuft, kein externer Verkehr.
   [VPN aktivieren] → System-Dialog.
   Optional-Hinweis: "Für maximale Wirkung: gehe in Android-Einstellungen
   → VPN → DopaminDetox → 'Always-On VPN' aktivieren."
   Tap auf Hinweis → öffnet entsprechende Settings.
   [Weiter]

Screen 10: Device Admin (optional)
   "Diese Berechtigung verhindert, dass die App einfach deinstalliert wird.
    Du kannst sie jederzeit über die App selbst entfernen — mit Cooldown."
   [Aktivieren] oder [Überspringen]

Screen 11: Fertig
   Fraunces, groß, ruhig.
   "Wir sehen uns, wenn du mich brauchst."
   [Fertig]
```

### 8.2 Normaler Block-Flow

```
Nutzer öffnet Instagram
   ↓
AppMonitorService erkennt com.instagram.android im Vordergrund
   ↓
Check: AccessGrantStore.hasActiveGrant("com.instagram.android")?
   → ja: nichts tun, Instagram läuft
   → nein: weiter
   ↓
ShieldDispatcher startet ShieldActivity mit Extra("pkg", "com.instagram.android")
   ↓
ShieldActivity holt vom ChallengeEngine eine passende Challenge
   ↓
Render: Fraunces-Headline ("Kurze Pause."), Subtext mit App-Name, Challenge-UI
   ↓
Drei mögliche Ausgänge:
   (a) Erfolgreich gelöst → AccessGrantStore.grant(pkg, 5min) → finish()
       → Instagram ist wieder vorne, läuft 5min ungestört
   (b) "Schließen" gedrückt → startHome() → finish()
       → Nutzer landet auf Home-Screen
   (c) Wegswiped (Recents) → wie (b), aber Stats-Eintrag "abandoned"
```

### 8.3 Settings-Änderung (Aufweichung)

```
Nutzer öffnet App, navigiert zu Settings → "Apps verwalten"
   ↓
Tippt auf Instagram, will den Block entfernen
   ↓
Confirm-Sheet erscheint:
   "Diese Änderung wird nicht sofort wirksam.
    Sie tritt am 18.05.2026, 14:23 Uhr in Kraft (in 24 Stunden).
    Du kannst sie bis dahin jederzeit zurücknehmen."
   [Abbrechen] [Änderung beantragen]
   ↓
Bei "beantragen": Passphrase-Eingabe (erstes Mal)
   ↓
PendingChange in DB gespeichert
   Notification scheduled für 24h später
   ↓
Im Settings-Screen erscheint die App nun mit einem Pending-Badge
"Wird entblockt am [Datum]"
   ↓
24h später: Notification → Tap → Re-Confirm-Sheet → Passphrase (zweites Mal)
   ↓
Erst jetzt wird die Änderung tatsächlich angewendet.
```

### 8.4 Bypass-Versuch: Accessibility deaktivieren

```
Nutzer öffnet Android-Settings → Accessibility → DopaminDetox
   ↓
AppMonitorService erkennt: com.android.settings im Vordergrund
                          + AccessibilityNodeInfo enthält Strings, die auf
                          unsere App-Konfiguration deuten
   ↓
ShieldDispatcher.dispatchSettingsGuard()
   → Overlay erscheint (via SYSTEM_ALERT_WINDOW): "Möchtest du den Schutz
     wirklich deaktivieren? Das erfordert eine 48h-Cooldown-Phase."
     [Ja, beantragen] [Abbrechen — zurück zur App]
```

### 8.5 Bypass-Versuch: App deinstallieren

Wenn Device Admin aktiv ist, blockiert Android die Deinstallation komplett. Der Nutzer wird zu den App-Settings geleitet und muss erst Device Admin entziehen — was wiederum eine *CRITICAL* Settings-Änderung ist und 48h Cooldown auslöst.

---

## 9. Datenmodell

### 9.1 Room-Tabellen

```kotlin
@Entity(tableName = "blocked_apps")
data class BlockedAppEntity(
    @PrimaryKey val packageName: String,
    val addedAt: Instant,
    val baseDifficulty: Difficulty,
    val enabledChallengeTypes: Set<ChallengeType>,   // JSON-serialized
    val grantDurationSeconds: Int = 300              // 5min default
)

@Entity(tableName = "attempts")
data class AttemptEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val packageName: String,
    val challengeType: ChallengeType,
    val difficulty: Difficulty,
    val outcome: Outcome,                            // SUCCESS, CANCELLED, FAILED, ABANDONED
    val timestamp: Instant,
    val durationMs: Long
)

@Entity(tableName = "reflection_entries")
data class ReflectionEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val packageName: String,
    val prompt: String,
    val response: String,
    val timestamp: Instant
)

@Entity(tableName = "pending_changes")
data class PendingChangeEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val type: ChangeType,                            // siehe ChangeImpact-Liste
    val payload: String,                             // JSON, je nach Type
    val requestedAt: Instant,
    val effectiveAt: Instant,
    val impact: ChangeImpact,
    val status: PendingStatus                        // PENDING, APPLIED, CANCELLED
)

@Entity(tableName = "dns_blocks")
data class DnsBlockEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val domain: String,
    val timestamp: Instant
)
```

### 9.2 DataStore

Nicht-strukturiert, schnell, reaktiv. Für:

- App-Einstellungen (Theme — eh nur dark — Audio-Optionen, etc.)
- Aktive Access Grants (vergänglich, wenn Service neugestartet wird)
- VPN-Status, letzter Blocklist-Sync-Timestamp

### 9.3 EncryptedSharedPreferences (Android KeyStore)

Hochsensible, manipulationsresistente Daten:

- Passphrase-Hash (PBKDF2, salt, hochwertige Iterationen)
- "Master-Lock"-Flag: wurde Onboarding erfolgreich abgeschlossen?
- Device-Admin-Status-Cache

---

## 10. Bypass-Resistenz — Layers

In Reihenfolge der Wirksamkeit:

**1. Cooldown auf Aufweichungen.**
Der wichtigste Schutz. Verhindert den Rückfallmoment.

**2. Passphrase + Doppel-Bestätigung.**
Selbst wenn du jetzt willst, brauchst du den Zettel.

**3. Accessibility-Self-Defense.**
Wenn du in System-Settings unsere Accessibility-Berechtigung deaktivieren willst, fängt der Watchdog das ab und zwingt dich, den Cooldown-Flow durchzulaufen.

**4. Always-On VPN + "Block connections without VPN".**
Schaltest du das VPN aus, hat Android Order, *gar keinen Traffic* mehr zuzulassen, bis das VPN wieder läuft. Das macht "VPN schnell aus, dann surfen" unmöglich.

**5. Device Admin.**
Verhindert direkte Deinstallation. Entfernen erfordert Cooldown.

**6. DoH-Block.**
Wir blockieren auch die IPs bekannter DNS-over-HTTPS-Endpoints, damit Chrome/Firefox auf System-DNS zurückfallen.

### Akzeptierte Limits

Diese Bypass-Pfade machen wir bewusst *nicht* zu, weil der Aufwand nicht skaliert oder weil sie als "Notausgang" erhalten bleiben sollen:

- **Factory Reset.** Wer das Telefon neu aufsetzt, kommt raus. Das ist okay — es ist nuklear und kostet Lebenszeit.
- **ADB / Custom Recovery.** Wer Lust auf 30 Minuten Terminal hat, hat sich's bewusst entschieden.
- **Zweites Telefon / anderer Browser.** Wir blockieren nur dieses Gerät.

Das *ist* der Sinn. Wir wollen Friktion in den schwachen Momenten, kein Gefängnis.

---

## 11. Berechtigungen — vollständige Liste

| Permission | Wozu | User-Action |
|---|---|---|
| `BIND_ACCESSIBILITY_SERVICE` | App-Erkennung | Manuell in Settings |
| `SYSTEM_ALERT_WINDOW` | Settings-Guard-Overlay | Settings → Spezielle Apps |
| `REQUEST_IGNORE_BATTERY_OPTIMIZATIONS` | Service nicht killen | Onboarding-Dialog |
| `BIND_VPN_SERVICE` | DNS-Filter | System-Dialog |
| `BIND_DEVICE_ADMIN` | Uninstall-Schutz | Onboarding (optional) |
| `POST_NOTIFICATIONS` | Cooldown-Notifications | Standard Android-13+-Dialog |
| `RECEIVE_BOOT_COMPLETED` | Service nach Reboot starten | Standard |
| `FOREGROUND_SERVICE` + `FOREGROUND_SERVICE_SYSTEM_EXEMPTED` | VPN-Foreground | Standard |
| `QUERY_ALL_PACKAGES` | App-Liste im Onboarding | Standard (für Sideload unkritisch) |

---

## 12. Defaults & Konfigurationsmatrix

| Setting | Default | Min | Max | Cooldown bei Verringerung? |
|---|---|---|---|---|
| Cooldown-Dauer | 24h | 12h | 168h (1 Woche) | Ja, SOFTENING |
| Grant-Dauer pro Solve | 5min | 1min | 15min | Ja, SOFTENING |
| Base-Difficulty | MEDIUM | EASY | HARD | Ja, SOFTENING |
| Eskalations-Schwelle | 3 Trigger / 1h | 2 | 10 | Ja, SOFTENING |
| **Sleep Mode** | **an, 22:00–06:00** | — | — | **Ja, SOFTENING bei Verkleinerung, CRITICAL bei Aus** |
| Whitelist-Fenster | nicht implementiert | — | — | — |
| Audio in Atemübung | aus | — | — | Sofort |
| **Weekly Summary Notification** | **an** | — | — | Sofort |
| Block-Notifications (jedes Triggern) | aus | — | — | Sofort |
| Blocklist-Sync-Frequenz | wöchentlich | täglich | monatlich | Sofort |

---

## 13. Phasen-Bauplan

### Phase 1 — Foundation (1-2 Wochenenden)

**Ziel:** Beim Öffnen einer fest verdrahteten Instagram-Detection-Liste erscheint ein Shield mit einer Mathe-Aufgabe. Wenn gelöst, kommt man rein.

**Deliverables:**

- Gradle-Multi-Module-Setup, Version Catalog, Convention Plugins
- `core-ui` mit Tokens, Theme, Typography
- `AppMonitorService` (Accessibility) mit Logging
- `ShieldActivity` mit primitiver Math-Challenge
- Hardkodierte Blocklist in `BuildConfig`
- Permissions manuell setzen, kein Onboarding-Flow

**Akzeptanz:** Instagram öffnen → Shield erscheint in <300ms → Math-Aufgabe lösen → Instagram nutzbar für 5min.

### Phase 2 — Challenge-Engine + Settings-UI + Sleep Mode (2 Wochenenden)

**Ziel:** App ist konfigurierbar und nutzbar im Alltag. Sleep Mode ist drin.

**Deliverables:**

- Alle vier Challenge-Typen (Math, Breathing, Reflection, Wait)
- `ChallengeEngine` mit Zufallsauswahl und Eskalation
- `SleepModeController` mit Standard-Fenster 22:00–06:00 und Difficulty-Override
- Visuelle Sleep-Mode-Differenzierung im Shield (kühlerer Hintergrund, Mond-Glyph)
- Room-DB für Attempts, Reflections, BlockedApps, SleepModeConfig
- Compose-Settings-Screen mit App-Auswahl-Liste und Sleep-Mode-Konfiguration
- Basis-Dashboard mit Hero-Stat
- **Journal Mode View**: chronologische Liste aller Reflection-Einträge, sortier- und durchsuchbar, lokal verschlüsselt

**Akzeptanz:** Über die App lassen sich Apps zur Blocklist hinzufügen/entfernen, Challenge-Typen togglen, Schwierigkeit einstellen. Stats werden aufgezeichnet.

### Phase 3 — Cooldown + Passphrase (1 Wochenende)

**Ziel:** Bypass-Resistenz Stufe 1.

**Deliverables:**

- `CooldownManager` mit `PendingChange`-Queue
- Onboarding-Passphrase-Generierung + Hash-Storage
- Re-Confirm-Flow per Notification
- Settings-Screen zeigt Pending-Änderungen mit Restzeit

**Akzeptanz:** Eine App aus der Blocklist zu entfernen löst Cooldown aus. 24h später kommt Notification. Erst nach zweiter Passphrase-Eingabe wirkt die Änderung.

### Phase 4 — DNS-VPN für Porn-Blocking (2 Wochenenden — komplexester Teil)

**Ziel:** Web-Blocking funktioniert systemweit.

**Deliverables:**

- `DnsVpnService` mit lokalem DNS-Resolver
- Steven-Black-Blocklist-Sync (WorkManager + OkHttp)
- Blocklist-Custom-Entries (Settings)
- DoH-IP-Block (gesammelte Liste, statisch)
- Stats: blockierte Domains pro Tag

**Akzeptanz:** Adult-Sites laden in Chrome, Firefox, Brave, jeder App nicht mehr. Blocklist updated wöchentlich. DoH-Versuche via Chrome werden abgefangen.

### Phase 5 — Härtung (1 Wochenende)

**Ziel:** Bypass-Resistenz Stufe 2 — der wirklich harte Teil.

**Deliverables:**

- Accessibility-Settings-Guard (Watchdog erkennt Manipulationsversuch)
- Device-Admin-Integration
- Always-On-VPN Onboarding-Hinweis
- Settings-Read-Only-Mode wenn Cooldown läuft

**Akzeptanz:** Versuch, Accessibility in System-Settings zu deaktivieren, wird abgefangen. Deinstallation ist ohne App-Cooldown nicht möglich.

### Phase 6 — Polish, Notifications & Onboarding (1-2 Wochenenden)

**Ziel:** Echtes Onboarding, Notification-System, finaler visueller Schliff.

**Deliverables:**

- 11-Screen-Onboarding wie in 8.1 beschrieben
- Fraunces-Font integriert, alle Display-Texte gesetzt
- Atemübungs-Visual polished, Haptik durchgehend
- `NotificationCenter` voll implementiert (alle Channels, Cooldown-Reminder, VPN-Statuswechsel, Service-Interrupt-Warnung)
- WorkManager-Job für Weekly-Summary (Sonntag 18:00)
- Stats-Screen mit Weekly-Summary
- Custom App-Icon (minimalistisch, monochrom, abstrakter Bogen)

**Akzeptanz:** Erstinstallation führt durch Onboarding, danach ist alles eingerichtet. UI fühlt sich konsequent und ruhig an.

---

## 14. Entschiedene Punkte (mit Begründung)

Diese Punkte waren ursprünglich offen; die Entscheidungen sind hier dokumentiert, damit sie bei späteren Phasen nicht erneut diskutiert werden.

- **Whitelist-Fenster — RAUS.** Wird nicht implementiert. Begründung: kann Loops erzeugen ("ich öffne kurz im Fenster, finde nichts, der nächste Trigger ist gleich wieder hier"). Wenn wirklich nötig, kann die App per *HARDENING*-sofort wieder verschärft werden, aber Aufweichungs-Fenster widersprechen dem Konzept.
- **Journal Mode View — JA.** Die Reflection-Einträge sind eine wertvolle Daten-Spur — was hat dich an welchem Tag in welche App getrieben? Ein durchsuchbares, sortierbares Journal in den Stats wird gebaut. Lokal verschlüsselt (siehe 9.3). Kein Export-Knopf default; Export ist eine *CRITICAL*-Operation mit Cooldown.
- **Notifications — JA, eingebaut.** Detail-Spec siehe neue Subsektion 6.7. Funktionale Notifications (Cooldown-Reminder, VPN-Statuswechsel, Service-Interrupt) immer an. Wöchentliche Summary-Notification (Sonntags) togglebar, default an. Keine Motivations-Pings, keine Streak-Reminders, keine Re-Engagement-Maschinerie.
- **Sleep Mode — JA, prominent.** Detail-Spec siehe neue Subsektion 6.8. Default-Aktiv von 22:00 - 06:00. In diesem Zeitfenster wird *jede* Challenge auf `HARD` gesetzt, die Eskalations-Schwelle halbiert, und Reflection-Challenges sind häufiger. Visuell erkennbar (Shield-Hintergrund kühler). Sleep-Mode-Zeiten sind konfigurierbar mit `HARDENING`-sofort-Wirkung; Lockerung mit SOFTENING-Cooldown.
- **App-Icon — Richtung bestätigt.** Minimalistisch, monochrom, abstraktes Symbol. Konkret: ein angedeuteter Bogen oder eine Schwelle in Off-White auf dunklem Hintergrund. Wird in Phase 6 finalisiert.

---

## 15. Anhang: Inspirations-Referenzen

- **Aesthetic**: Linear, Things 3, Arc Browser, Geist (Vercel), Are.na
- **Wellness-Tone**: Headspace, Opal, One Sec, Calm
- **Friktions-Mechanik**: One Sec, Brick, Jomo, ScreenZen
- **Anti-Inspiration** (was wir *nicht* werden wollen): Forest (Gamification), Cold Turkey (Drohung), StayFree (Daten-Wand), Apps mit "Streaks" als Hauptfeature

---

*Ende des Dokuments. Live-Doc — jede Phase darf hier Anpassungen einbringen.*
