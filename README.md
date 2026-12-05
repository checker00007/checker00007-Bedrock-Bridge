# checker00007 Bedrock Bridge v0.4.0

Werbefreie Android-Bridge für einen Bedrock-Client im selben WLAN. Im NetherNet-Modus bietet das Smartphone für jeden angenommenen Join einen lokalen ICE-Kandidaten an. Es leitet UDP-Pakete zwischen der Konsole und der im Profil eingestellten Adresse und Portnummer weiter. ICE, DTLS und SCTP laufen zwischen Minecraft und Geyser. Die Bridge benötigt weder Xbox-Zugangsdaten noch einen eigenen DTLS-Schlüssel.

[Android-APK v0.4.0 herunterladen](https://github.com/checker00007/checker00007-Bedrock-Bridge/releases/download/v0.4.0/checker00007-Bedrock-Bridge-v0.4.0-debug.apk)

## Installation und Beitritt

1. Installiere die signierte Test-APK aus dem v0.4.0-Release. Der Workflow verwendet Android-Debug-Signierung. Ein Update über eine bestehende APK setzt denselben Signaturschlüssel voraus. Vor einer Deinstallation die Serverprofile separat notieren.
2. Smartphone und Xbox mit demselben lokalen Netz verbinden. Im vorhandenen Profil NetherNet wählen und den extern weitergeleiteten UDP-Port als Serverport eintragen. Das HTTP- oder HTTPS-Signaling muss zu Geysers vorhandener Konfiguration passen.
3. **LAN starten** antippen und die Welt auf der Xbox öffnen. Die Diagnose meldet die erste Weiterleitung von der Konsole und die erste Antwort vom Server getrennt. Beide Meldungen belegen UDP-Verkehr. Ein erfolgreicher Login und eine spielbare Welt erfordern einen eigenen Spieltest.
4. Nach einem Serverneustart die Welt erneut aus der LAN-Liste öffnen. Jede Anfrage bekommt einen neuen Relay. Nach 60 Sekunden ohne Verkehr schließt er seine Sockets. Ein WLAN-Wechsel beendet die Sitzungen auf dem alten Netz. Bei einem vom System beendeten Dienst fordert die App eine erneute Zustellung des Startauftrags an.

Eine HTTP-401-Antwort entsteht vor der Zuweisung eines Relay. Die App kann eine von Geyser abgelehnte Xbox-Identität nicht neu signieren. Spielerauthentifizierung und Floodgate bleiben beim bestehenden Server. Eine laufende Spielwelt kann nach einem Serverneustart einen neuen Beitritt erfordern.

## Bestehende Profile bei Signaturwechsel sichern

Solange v0.3.0 noch installiert ist, kann ein autorisierter PC mit Android Platform Tools die Profildatei der debuggable APK sichern. Unter Windows diese Befehle in **cmd.exe** ausführen. Die Umleitung schreibt in das aktuelle Verzeichnis.

```sh
adb shell am force-stop de.checker00007.bedrockbridge
adb exec-out run-as de.checker00007.bedrockbridge cat shared_prefs/servers.xml > bedrock-bridge-servers.xml
```

Die Datei vor einer Deinstallation öffnen und die erwarteten Profile prüfen. Nach Installation der neuen APK die App einmal öffnen. Bei geschlossener App lassen sich die gesicherten Profile wieder einspielen.

```sh
adb shell am force-stop de.checker00007.bedrockbridge
adb shell run-as de.checker00007.bedrockbridge mkdir -p shared_prefs
adb shell -T "run-as de.checker00007.bedrockbridge sh -c 'cat > shared_prefs/servers.xml'" < bedrock-bridge-servers.xml
```

## Verifikation

Die JVM-Tests verwenden unter anderem echte UDP-Sockets auf Loopback. Sie prüfen fünf aufeinanderfolgende Sitzungen mit bidirektionalem Datentransport, unverändertem Fingerprint und geschlossenen Relay-Sockets. Es sind weder echte Xbox-Beitritte noch ein Nachweis für eine bestimmte Geyser- oder Floodgate-Version. Der Workflow startet zusätzlich zwei aiortc-Endpunkte, überträgt binäre Nutzdaten über ICE, DTLS und SCTP und prüft deren Rückweg. Der Neustarttest startet den lokalen HTTP-Testserver auf demselben Port erneut und sendet einen verspäteten LAN-Kandidaten. Ein Wechsel der lokalen IPv4-Adresse wird mit Loopback-Adressen simuliert. Der Workflow baut die APK und prüft ihre Signatur mit apksigner.

## Quellcode, Referenzen und Lizenzen

| Projekt | Lizenz | Bezug |
| --- | --- | --- |
| [Pugmatt/BedrockConnect](https://github.com/Pugmatt/BedrockConnect) | GPL-3.0 | Standalone-Server und Transfertechnik untersucht. Kein Code übernommen. |
| [paddedhelmets/bedrockproxy](https://github.com/paddedhelmets/bedrockproxy/tree/d3fa0ec) | MIT | Referenz für transparentes RakNet-Relay und LAN-zu-HTTP-Signaling. Die Android-App nutzt eine eigene Kotlin-Implementierung. |
| [df-mc/go-nethernet v1.0.26](https://github.com/df-mc/go-nethernet/tree/v1.0.26/discovery) | MIT | Vorlage für das binäre LAN-Format und dessen Kodierung. |
| [Geyser Xbox-LAN-Bericht](https://github.com/GeyserMC/Geyser/pull/6896) | Geyser-Projekt | Dokumentiert Xbox-spezifische Discovery- und Login-Unterschiede. Kein Code übernommen. |

Die App steht unter [Apache-2.0](LICENSE). MIT-Hinweise liegen in [notices](notices).

## Build

JDK 17, Android SDK 35, Build Tools 35.0.0 und Gradle 8.11.1.

```sh
gradle :app:testDebugUnitTest :app:assembleDebug
```

Der Workflow prüft die APK-Signatur vor dem Upload. Der Build liegt lokal unter `app/build/outputs/apk/debug/app-debug.apk`.

