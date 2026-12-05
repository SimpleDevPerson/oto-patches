# Oto Music Patches

Due patch selezionabili singolarmente per Oto Music `com.piyush.music`, versione `5.1.8`, versionCode `280050108`. Entrambe sono disattivate per impostazione predefinita. Il bundle è in `build/libs/oto-patches-1.0.0.mpp`.

| Patch | Comportamento |
| --- | --- |
| Coda prioritaria | Nei flussi di avvio esplicito casuale, distingue i brani aggiunti a mano con l’etichetta **Coda** e quelli mescolati con **Canzoni successive**. **Aggiungi alla coda** accoda alla lista manuale, **Riproduci dopo** inserisce in testa. Le rimozioni e il riordino della lista manuale usano i controlli di Oto. |
| Scrobbling Last.fm | Aggiunge **Last.fm** alle impostazioni. Usa i metadati dei brani locali e registra gli ascolti oltre 30 secondi di durata al minore fra metà durata e quattro minuti di riproduzione effettiva. |

## Build

Il progetto deriva dal template ufficiale al commit `4373175558b018152dc68025bfde0f9fa3f63da5`, con il wrapper e la struttura dei sorgenti e delle estensioni del template. La build usa direttamente le API pubbliche del Patcher incluse nel JAR ufficiale di Morphe Desktop. Questo permette di compilare anche senza un token GitHub Packages. [Template Morphe](https://github.com/MorpheApp/morphe-patches-template/tree/4373175558b018152dc68025bfde0f9fa3f63da5)

| Strumento | Versione usata |
| --- | --- |
| JDK | OpenJDK 25.0.1 |
| Gradle Wrapper | 9.7.1, con SHA-256 nel wrapper |
| Compilatore Kotlin | 2.4.0, incluso in Gradle 9.7.1 |
| Android SDK | Platform 36 e Build Tools 36.0.0 |
| Morphe Desktop / Patcher | 2.6.3 / 2.8.2 |
| Analisi | JADX e baksmali inclusi in JADX 1.5.7, `aapt2` dei Build Tools 36.0.0 |

Da PowerShell, nella radice di questo progetto, con Android Platform 36 e Build Tools 36.0.0 installati.

```powershell
# Imposta ANDROID_HOME sul percorso di Android SDK.
$sdk = $env:ANDROID_SDK_ROOT
if (-not $sdk) { $sdk = $env:ANDROID_HOME }
if (-not $sdk) { throw 'Imposta ANDROID_HOME sul percorso di Android SDK.' }
$work = Join-Path $env:TEMP 'oto-morphe-build'
New-Item -ItemType Directory -Force $work | Out-Null
$cli = Join-Path $work 'morphe.jar'
Invoke-WebRequest 'https://github.com/MorpheApp/morphe-desktop/releases/download/v2.6.3/morphe-desktop-2.6.3-all.jar' -OutFile $cli
.\gradlew.bat "-PandroidSdk=$sdk" "-PmorpheDesktop=$cli" clean build
```

Il task `build` esegue i test e crea il MPP con le classi JVM, il DEX delle patch e i due MPE. Per eseguire solo i test usa `.\gradlew.bat "-PandroidSdk=$sdk" test`. La build verifica lo SHA-256 del JAR di Morphe Desktop. Se ometti `-PmorpheDesktop`, il task `morpheTools` scarica e verifica lo stesso JAR in `build/tools`. [Morphe Desktop v2.6.3](https://github.com/MorpheApp/morphe-desktop/releases/tag/v2.6.3)

Se la cache Gradle del profilo è di sola lettura, imposta `$env:GRADLE_USER_HOME = Join-Path $work 'gradle-home'` prima di invocare il wrapper.

## Applicazione

Morphe Desktop 2.6.3 accetta l’APKM fornito, fonde i 36 moduli e produce un APK firmato che include le librerie dei quattro ABI. `base.apk` serve per l’analisi. I comandi qui sotto usano l’archivio completo per ciascuna prova. [Morphe Desktop](https://github.com/MorpheApp/morphe-desktop/tree/v2.6.3)

```powershell
$apkm = (Resolve-Path -LiteralPath (Read-Host 'Percorso del file APKM di Oto Music 5.1.8')).Path
$mpp = (Resolve-Path .\build\libs\oto-patches-1.0.0.mpp).Path
java -jar $cli list-patches --patches $mpp --with-versions --with-packages
$verify = @('--exclusive', '--validate', "--verify-with-sdk=$sdk", '-p', $mpp)
java -jar $cli patch @verify -e 'Coda prioritaria' -o "$work\queue.apk" -r "$work\queue.json" $apkm
java -jar $cli patch @verify -e 'Scrobbling Last.fm' -o "$work\lastfm.apk" -r "$work\lastfm.json" $apkm
java -jar $cli patch @verify -e 'Coda prioritaria' -e 'Scrobbling Last.fm' -o "$work\both.apk" -r "$work\both.json" $apkm
```

L'output e la firma di test si trovano nella cartella temporanea. Usa un emulatore o un dispositivo separato dal profilo con i dati Oto dell’utente. Per installare sulla copia di test, esegui `adb -s SERIAL_TEST install "$work\both.apk"` dopo aver verificato il seriale con `adb devices -l`. Il package rimane `com.piyush.music`.

## Coda prioritaria

Il punto di inserimento usa le occorrenze di `QueueSong`. L’ordine effettivo è rappresentato nella timeline nativa di Oto, condivisa da schermata coda, servizio e comandi di sistema. La timeline contiene lo storico, la coda manuale e il seguito mescolato. Il cursore nativo e le occorrenze consumate determinano cosa è ancora in attesa. Il servizio identifica il brano precaricato e ricontrolla la scelta al passaggio, compresi MediaPlayer, gapless FFmpeg e crossfade. Le aggiunte non consumano il brano casuale precaricato.

Il percorso **Precedente** usa lo storico di Oto. **Ripeti tutto** torna all’inizio della sequenza mescolata senza rimettere in attesa le aggiunte già riprodotte. La ripetizione del singolo brano conserva il percorso automatico di Oto. Le due liste usate dalla persistenza nativa conservano il tipo di occorrenza. Le code già salvate nella forma originale sono leggibili dalla patch. Disattivare la modalità casuale in Oto chiude la sessione prioritaria corrente.

## Last.fm

Apri **Impostazioni → Last.fm → Collega account**. Inserisci chiave e segreto della tua applicazione API Last.fm, autorizza nel browser, torna in Oto e conferma. Attiva **Scrobbling**. Il flusso usa `auth.getToken`, autorizzazione nel browser e `auth.getSession`. L’API key, il segreto e la sessione locale sono cifrati con Android Keystore. Il token di autorizzazione resta in memoria durante il collegamento. [Autenticazione Last.fm](https://www.last.fm/pt/api/authspec) · [Creazione account API](https://www.last.fm/api/account/create)

La coda persistente conserva i brani qualificati nell’ordine di arrivo e li associa all’account e alla sua chiave API. Gli errori temporanei sono ritentati in background. Scollegare o sospendere lo scrobbling sospende gli invii. Gli elementi in attesa riprendono con lo stesso account, la stessa chiave API e lo scrobbling attivo. [Specifiche di scrobbling](https://www.last.fm/es/api/scrobbling) · [track.scrobble](https://www.last.fm/ja/api/show/track.scrobble)

La patch Scrobbling per YouTube Music è servita come riferimento per l’integrazione fra eventi, configurazione e servizio di invio. L’implementazione qui usa codice proprio e credenziali configurate dall’utente. La licenza e l’attribuzione del template sono in [LICENSE](LICENSE) e [NOTICE](NOTICE). [Patch Scrobbling di Morphe per YouTube Music](https://github.com/MorpheApp/morphe-patches/pull/1856/files)

## Verifica

| Controllo | Risultato |
| --- | --- |
| Identità input | SHA-256 APKM `bb01ef8ee44ed3ff77036a1c819c23315331c25f8827076f2f27b8ac8ef6e25e`. SHA-256 del base APK `0afb5611ab5fcb10513f34d0691b6f636d57110b998d59e38f7dc32f7fb82cd1`. |
| Analisi input | Manifest, tabella risorse, `classes.dex` e `classes2.dex` ispezionati fuori dal progetto. I fingerprint verificano descrittori, riferimenti e cardinalità dei punti di inserimento. |
| Test automatizzati | 61 asserzioni JVM. Ordine, inserimento in testa, rimozione, riordino, successivi consecutivi, ripetizione, persistenza dei tipi di occorrenza, durata, pausa, seek, ripetizione dello stesso brano, autenticazione e consegna su server HTTP locale. Il test di riavvio riapre un archivio di test e verifica l’isolamento per account. |
| Applicazione APKM | Coda prioritaria, Scrobbling Last.fm e combinazione riusciti con codice di uscita 0. La verifica SDK di DEX e APK è riuscita in tutti e tre i casi. Rapporti JSON e log in `$work`. |
| Dispositivo e account reale | Rimangono da eseguire. Durante il lavoro ADB non vedeva dispositivi e non era presente un emulatore Android. Il server finto non usa credenziali reali. |

Sulla copia Android verifica l’avvio e ripeti questi scenari con file locali.

1. Inizia con A in riproduzione e B, C, D fra le canzoni successive. Aggiungi X e Y. Verifica A → X → Y → B → C → D. Aggiungi Z mentre suona Y e verifica che preceda B.
2. Ripeti dopo il precaricamento di B, con gapless e crossfade disattivati e poi nelle rispettive configurazioni attive. Prova il riordino, la rimozione, «Riproduci dopo», due pressioni di «Successivo», «Precedente», le modalità di ripetizione, i duplicati, la fine della sequenza e il ripristino dopo riavvio.
3. Collega l’account Last.fm su Android. Prova una traccia breve, una traccia con pause e seek e due ascolti della stessa traccia. Riproduci oltre soglia senza rete, riavvia Oto e riconnetti la rete. Verifica attività e timestamp nell’account configurato.
