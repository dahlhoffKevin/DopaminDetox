# DopaminDetox

Ein Inhaltsfilter für mein eigenes Android-Handy (Galaxy S25 Ultra). Er
sperrt explizite Seiten im ganzen System und lässt sich nur mit einem
Notfallcode einer Vertrauensperson pausieren oder aufheben. Sideload-only,
kein Play-Store-Produkt.

Das App-Blocking erledigt [Brick](https://getbrick.com); DopaminDetox
schützt Brick zusätzlich vor Deinstallation und Beenden.

---

## Was die App macht

**Filter (gilt für alle Apps):**

- Lokaler DNS-Filter als VPN. Nur DNS-Anfragen laufen durch die App, der
  übrige Datenverkehr geht normal weiter.
- ~76.000 mitgelieferte Erwachsenen-Domains plus eigene Domains, jeweils mit
  allen Subdomains.
- SafeSearch für Google, Bing und DuckDuckGo und der eingeschränkte Modus für
  YouTube werden per DNS erzwungen, auch in der YouTube-App.
- Bekannte DNS-over-HTTPS-Anbieter sind gesperrt, Firefox schaltet sein
  eigenes DoH über die Mozilla-Canary-Domain ab.

**Chrome-Richtlinien:** kein Inkognito, kein eigenes Secure DNS, SafeSearch,
YouTube-Einschränkung und eine Sperrliste für **einzelne Seiten und Pfade**
(z. B. `reddit.com/r/xyz`). Prüfbar in Chrome unter `chrome://policy`.

**Device Owner** (einmalig per ADB eingerichtet) sperrt:

| Sperre | Wozu |
|---|---|
| Always-on-VPN | lässt sich nicht trennen, startet nach einem Absturz sofort neu |
| VPN- und Privates-DNS-Einstellungen | kein anderes VPN, kein eigener DNS-Server |
| Deinstallieren, Beenden, Daten löschen | für DopaminDetox und Brick |
| Entwickleroptionen / ADB | kein Aushebeln per Computer (außer im Entwicklermodus, siehe unten) |
| Abgesicherter Modus | würde die App deaktivieren |
| Zurücksetzen über die Einstellungen | |
| Weitere Nutzer, Arbeitsprofil, App-Klone, Private Space | kein Profil ohne Filter |
| Datum und Uhrzeit | Pausen und Wartezeiten lassen sich nicht abkürzen |

**Android Auto** ist vom Tunnel ausgenommen, damit es weiter verbindet. Es
zeigt selbst keine Webinhalte an; für alle anderen Apps bleibt der Filter
aktiv.

## Notfallausstieg

Bei der Einrichtung erzeugt die App **10 Einmal-Codes**. Nur die
Vertrauensperson sieht und verwahrt sie. Jeder Code funktioniert genau
einmal.

| Aktion | Code? | Wirkung |
|---|---|---|
| Domain oder Seite sperren, SafeSearch einschalten | nein | sofort |
| Eintrag in den ersten 10 Minuten wieder entfernen | nein | sofort (Tippfehler) |
| Eintrag später entfernen, SafeSearch/YouTube-Einschränkung aus | 1 Code | sofort |
| **Pause** (15 Min, 1 h oder 4 h) | 1 Code | sofort, danach automatisch wieder aktiv |
| **Komplett aufheben** | 2 Codes | Antrag → 24 h warten → bestätigen |
| **Entwicklermodus** (ADB erlauben) | 1 Code | sofort und dauerhaft, Ausschalten ohne Code |
| Neue Codes erzeugen | 1 Code | alte Codes werden ungültig |

Während einer Pause ist nur der DNS-Filter aus. Alle anderen Sperren
bleiben, auch die ADB-Sperre und die Chrome-Richtlinien (inklusive Chromes
eigenem Erwachsenenfilter). Die Pause ist für technische Notfälle gedacht,
nicht zum Surfen auf gesperrten Seiten.

Nach drei falschen Eingaben gibt es eine Wartezeit, die sich mit jedem
weiteren Fehlversuch verdoppelt (bis 24 h).

### Entwicklermodus

Erlaubt ADB und Entwickleroptionen dauerhaft, Filter und alle anderen Sperren
laufen weiter. Am Emulator (Android 17) geprüft: `pm clear`, `pm uninstall`
und `pm disable-user` werden für DopaminDetox abgelehnt, `am force-stop`
bleibt wirkungslos, privates DNS springt sofort zurück.

Was mit ADB trotzdem geht und den Schutz schwächt:

- `settings put global http_proxy …`: Verkehr über einen Proxy, z. B. am PC.
- `cmd alarm set-time …`: Uhr verstellen und damit Pausen verlängern oder die
  24-Stunden-Wartezeit abkürzen. Einen Code ersetzt das nicht.

---

## Bauen

| Tool | Version |
|---|---|
| Android Studio | aktuell |
| Gradle-JDK | **17** (Android Studio: *Settings → Build Tools → Gradle → Gradle JDK → Download JDK… → 17*) |
| Gradle | 8.9 (über den Wrapper) |

Die `gradle-wrapper.jar` ist nicht eingecheckt; Android Studio erzeugt sie
beim ersten Sync. Ohne Studio, einmalig mit einer beliebigen Gradle-Installation:

```powershell
gradle wrapper --gradle-version 8.9
```

Zwei Varianten:

- **Debug** (`com.dopamindetox.app.debug`): Testmodus. ADB und Zurücksetzen
  bleiben erlaubt, und die App ist `testOnly`, lässt sich also per ADB wieder
  als Device Owner austragen. Für den Probelauf.
- **Release** (`com.dopamindetox.app`): der Ernstfall, sperrt alles.

```powershell
.\gradlew :app:assembleRelease
```

Die APK liegt dann unter `app/build/outputs/apk/release/app-release.apk`.

> **Signatur aufheben!** Release-Builds werden mit dem Debug-Schlüssel dieses
> Rechners signiert (`%USERPROFILE%\.android\debug.keystore`). Updates lassen
> sich nur mit demselben Schlüssel installieren, und nach der Einrichtung
> gibt es kein ADB mehr. Den Schlüssel also sichern.

---

## Einrichtung auf dem Galaxy S25 Ultra

### 0. Probelauf (empfohlen)

Den kompletten Ablauf einmal mit dem **Debug-Build** durchspielen: Filter,
Chrome, Pause mit Code und die vollständige Aufhebung. Im Debug-Build dauert
die Wartezeit bis zur Bestätigung nur 2 Minuten statt 24 Stunden. Notfalls
lässt er sich auch per ADB austragen:

```powershell
adb shell dpm remove-active-admin com.dopamindetox.app.debug/com.dopamindetox.feature.lockdown.ProtectionAdminReceiver
```

```powershell
adb uninstall com.dopamindetox.app.debug
```

Erst wenn alles passt, den Release-Build einrichten.

### 1. Handy vorbereiten

Android erlaubt einen Device Owner nur, wenn **keine Konten** und **keine
weiteren Nutzer oder Profile** auf dem Gerät sind. Vorübergehend entfernen:

1. *Einstellungen → Konten und Sicherung → Konten verwalten*: **alle** Konten
   entfernen, also Google, **Samsung-Konto** und App-Konten wie WhatsApp,
   Microsoft oder Signal.
2. **Sicherer Ordner** löschen: *Einstellungen → Sicherheit und Datenschutz →
   Weitere Sicherheitseinstellungen → Sicherer Ordner → Weitere Einstellungen →
   Deinstallieren*. Vorher wichtige Inhalte herausholen.
3. **Dual Messenger** abschalten: *Einstellungen → Erweiterte Funktionen →
   Dual Messenger* und alle zweiten Apps entfernen.
4. Ein vorhandenes **Arbeitsprofil** löschen.
5. *Entwickleroptionen* aktivieren (7× auf *Einstellungen → Telefoninfo →
   Softwareinformationen → Buildnummer*) und **USB-Debugging** einschalten.

Prüfen, ob alles weg ist:

```powershell
adb shell pm list users
```

```powershell
adb shell dumpsys account
```

Es darf nur der Nutzer `0` erscheinen, und `Accounts: 0`.

### 2. Installieren und Device Owner setzen

```powershell
adb install app\build\outputs\apk\release\app-release.apk
```

```powershell
adb shell dpm set-device-owner com.dopamindetox.app/com.dopamindetox.feature.lockdown.ProtectionAdminReceiver
```

Erwartete Antwort: `Success: Device owner set to package …`

Häufige Fehler:

- *already some accounts on the device*: ein Konto ist noch da; die Ausgabe
  von `dumpsys account` zeigt, welche App es angelegt hat.
- *already several users on the device*: Sicherer Ordner, Dual Messenger
  oder ein Arbeitsprofil existiert noch.

Danach können alle Konten wieder hinzugefügt werden. Sicherer Ordner, Dual
Messenger und Arbeitsprofile bleiben ab jetzt gesperrt.

### 3. In der App

1. App öffnen. Der Schritt *Device Owner* sollte grün sein.
2. **Handy an die Vertrauensperson geben.** Sie schreibt die 10 Codes ab.
   Screenshots sind in der App gesperrt.
3. *Schutz jetzt aktivieren*.

Ab hier sind USB-Debugging und Entwickleroptionen gesperrt.

### 4. Prüfen

- In der Statusleiste erscheint das VPN-Schlüsselsymbol, die App zeigt *Geschützt*.
- *Einstellungen → Verbindungen → Weitere Verbindungseinstellungen → VPN* ist
  nicht mehr änderbar.
- Eine gesperrte Domain lädt nicht. Eine Google-Bildersuche ist gefiltert.
- In Chrome unter `chrome://policy` stehen `URLBlocklist`,
  `ForceGoogleSafeSearch` usw. mit Status *OK*.
- **Android Auto im Auto testen.** Verbindet es nicht, in der App *Filter
  während Android Auto pausieren* einschalten (kostet einen Code). Dann ist
  der Filter während jeder Fahrt aus.
- Andere Browser (Samsung Internet, Firefox, Opera …) in **Brick** sperren.
  Manche haben eingebaute Proxys, die einen DNS-Filter umgehen.

---

## Updates

ADB ist nach der Einrichtung gesperrt (außer im Entwicklermodus). Updates kommen als APK-Datei aufs
Handy, zum Beispiel per Cloud oder USB-Dateiübertragung, und werden über
*Eigene Dateien* installiert. Voraussetzung: dieselbe Paket-ID
(Release-Build) und derselbe Signaturschlüssel. Die Deinstallationssperre
blockiert Updates nicht.

## Was bewusst offen bleibt

- **Zurücksetzen über den Recovery-Modus** (Lauter + Power beim Start) lässt
  sich auf Samsung-Geräten nicht verhindern. Es löscht das komplette Handy.
- **"Find My Mobile"** über das Samsung-Konto kann das Handy aus der Ferne
  löschen. Gleiche Konsequenz.
- **URL-Muster** wirken nur in Chrome. Domains wirken überall.
- Apps mit fest eingebauter verschlüsselter DNS-Auflösung an unbekannte
  Server können den Filter umgehen. Gegen die bekannten Anbieter ist der
  Filter gesperrt.

---

## Projekt-Struktur

```
DopaminDetox/
├── app/                      # MainActivity, ProtectionCoordinator, ReconcileWorker
├── core/
│   ├── core-ui/              # Design-Tokens & Theme
│   └── core-data/            # Einstellungen (DataStore), Notfallcodes (verschlüsselt)
├── feature/
│   ├── feature-filter/       # DNS-VPN, Sperrliste, SafeSearch
│   ├── feature-lockdown/     # Device-Owner-Richtlinien, ProtectionManager (Code-Logik)
│   └── feature-settings/     # Oberfläche: Einrichtung, Übersicht, Sperrlisten, Notfall
└── build-logic/              # Convention-Plugins
```

Der `ProtectionCoordinator` ist die einzige Stelle, die entscheidet, ob der
Filter läuft und welche Richtlinien gelten. Der `ProtectionManager` ist die
einzige Stelle, die Einstellungen aufweicht, und prüft dafür die Codes.
