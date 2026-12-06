# Oto Music Patches

Quattro patch selezionabili singolarmente per Oto Music `com.piyush.music`, versione `5.1.8`, versionCode `280050108`. Le patch sono disattivate per impostazione predefinita. Il bundle è in `build/libs/oto-patches-1.0.0.mpp`.

| Patch | Comportamento |
| --- | --- |
| Coda prioritaria | Nei flussi di avvio esplicito casuale, **Coda** mostra lo storico della sessione, il brano corrente e le aggiunte manuali in attesa. **Riproduzione automatica** mostra il seguito della sequenza mescolata. **Aggiungi alla coda** accoda alla lista manuale, **Riproduci dopo** inserisce in testa. I controlli di Oto permettono di rimuovere i brani manuali in attesa e di trascinare ogni riga all’interno della sua sezione. |
| Scrobbling Last.fm | Aggiunge una pagina **Last.fm** accessibile dalla categoria **LAST.FM** sopra **REPLAYGAIN** nelle impostazioni **Audio**. Usa i metadati dei brani locali e registra gli ascolti oltre 30 secondi di durata al minore fra metà durata e quattro minuti di riproduzione effettiva. |
| Brani mancanti negli album | Completa la lista dell’album con righe grigie per le tracce senza un file locale e rende riproducibili i singoli della libreria con lo stesso titolo e artista. |
| Copertine per Collegamento al telefono | Pubblica la copertina già caricata da Oto nella sessione multimediale locale e nella notifica di riproduzione. |

## Aggiungi a Morphe Manager

[**Apri in Morphe Manager**](https://morphe.software/add-source?github=SimpleDevPerson/oto-patches&name=Oto%20Music%20Patches&app=com.piyush.music) · [Scarica il bundle `.mpp`](https://github.com/SimpleDevPerson/oto-patches/releases/latest)

La repository è privata. Per usare il link diretto, configura in Morphe Manager un token GitHub personale con permesso **Contents: Read-only** per `SimpleDevPerson/oto-patches`, in **Impostazioni → Aggiornamenti → GitHub PAT** (modalità Esperto). Apri il link su Android e conferma l’aggiunta della sorgente. Puoi anche inserire `https://github.com/SimpleDevPerson/oto-patches` in **Sorgenti → + → Remota**. [Guida alle sorgenti Morphe](https://github.com/MorpheApp/morphe-manager/blob/main/docs/patch-sources.md)

Per l’importazione locale, scarica il file `.mpp` dalla release accedendo a GitHub e selezionalo in **Sorgenti → + → Locale**.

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

Il task `build` esegue i test e crea il MPP con le classi JVM, il DEX delle patch e le estensioni MPE. Per eseguire solo i test usa `.\gradlew.bat "-PandroidSdk=$sdk" test`. La build verifica lo SHA-256 del JAR di Morphe Desktop. Se ometti `-PmorpheDesktop`, il task `morpheTools` scarica e verifica lo stesso JAR in `build/tools`. [Morphe Desktop v2.6.3](https://github.com/MorpheApp/morphe-desktop/releases/tag/v2.6.3)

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
java -jar $cli patch @verify -e 'Brani mancanti negli album' -o "$work\album.apk" -r "$work\album.json" $apkm
java -jar $cli patch @verify -e 'Copertine per Collegamento al telefono' -o "$work\artwork.apk" -r "$work\artwork.json" $apkm
java -jar $cli patch @verify -e 'Coda prioritaria' -e 'Scrobbling Last.fm' -e 'Brani mancanti negli album' -e 'Copertine per Collegamento al telefono' -o "$work\all.apk" -r "$work\all.json" $apkm
```

L'output e la firma di test si trovano nella cartella temporanea. Usa un emulatore o un dispositivo separato dal profilo con i dati Oto dell’utente. Per installare sulla copia di test, esegui `adb -s SERIAL_TEST install "$work\all.apk"` dopo aver verificato il seriale con `adb devices -l`. Il package rimane `com.piyush.music`.

## Copertine per Collegamento al telefono

Avvia su Android un brano locale con copertina e apri il lettore di **Collegamento al telefono** su Windows. Passa a un brano di un altro album e a uno senza copertina per verificare aggiornamento e cancellazione dell’immagine. La patch aggiunge una miniatura di massimo 256 pixel a `ART` e `DISPLAY_ICON` quando Oto pubblica `ALBUM_ART`. La stessa miniatura completa l’icona grande della notifica quando è vuota e corrisponde al brano attivo. [Android MediaMetadata](https://developer.android.com/reference/android/media/MediaMetadata)

## Brani mancanti negli album

Apri **Album** e seleziona un album locale con alcuni brani già indicizzati. La patch legge la tracklist dalla risposta `album.getInfo` che Oto richiede già per le informazioni dell’album. Se la risposta non fornisce la tracklist, cerca la pubblicazione su MusicBrainz, che Oto usa per i tag. In **Impostazioni → Immagini** tieni attivo **Scarica automaticamente i metadati**. La patch funziona indipendentemente da **Scrobbling Last.fm**. [API Last.fm](https://www.last.fm/it/api/show/album.getInfo) · [API MusicBrainz](https://musicbrainz.org/doc/MusicBrainz_API)

Per provare, tieni il primo e l’ultimo brano sotto il nome dell’album. Tieni un brano intermedio sotto il nome della pubblicazione come singolo, con titolo e artista corrispondenti. Lascia un altro brano intermedio assente. Nella scheda dell’album il singolo deve essere riproducibile nella sua posizione e la traccia assente deve apparire in grigio con **Non disponibile**. **Riproduci** e **Casuale** includono il singolo e saltano le righe grigie. Il matching normalizza maiuscole, spazi e Unicode. In caso di più file con gli stessi crediti, preferisce la durata più vicina a quella di catalogo.

Le righe grigie usano il layout nativo dei brani. La prima ricerca parte appena si apre l’album. Dopo il primo caricamento, Oto Music Patch può riaprire la tracklist anche offline e dopo il riavvio. La cache conserva fino a 64 album per 30 giorni.

## Coda prioritaria

Il punto di inserimento usa le occorrenze di `QueueSong`. L’ordine effettivo è rappresentato nella timeline nativa di Oto, condivisa da schermata coda, servizio e comandi di sistema. La timeline contiene lo storico, la coda manuale e il seguito mescolato. Il cursore nativo e le occorrenze consumate determinano cosa è ancora in attesa. Il servizio identifica il brano precaricato e ricontrolla la scelta al passaggio, compresi MediaPlayer, gapless FFmpeg e crossfade. Le aggiunte non consumano il brano casuale precaricato.

Aprendo il pannello durante la sessione prioritaria, la lista parte dalla sezione **Coda**. I brani già riprodotti restano nella stessa sezione anche quando si torna a un brano precedente. Il confine viene salvato con la coda e si azzera quando riparte la sequenza casuale. Il pulsante di Oto per raggiungere il brano corrente continua a portare alla riga attiva. Le intestazioni **Coda** e **Riproduzione automatica** usano entrambe Roboto Flex a 26 sp, con un separatore di 1 dp sotto ciascuna. Il layout nasconde il titolo centrato **In coda** e conserva la maniglia.

Toccare un brano in **Riproduzione automatica** lo fa partire subito e lo inserisce in **Coda** quando il player accetta la sorgente. Gli altri brani della sequenza mantengono il proprio ordine e le aggiunte manuali in attesa mantengono la precedenza per il prossimo passaggio.

Le maniglie di Oto riordinano tutti i brani di **Coda**, compreso quello in riproduzione. Nel seguito automatico si possono riordinare i brani all’interno di **Riproduzione automatica**. Se il brano corrente viene trascinato, la riproduzione continua sulla stessa occorrenza. I brani manuali ancora in attesa mantengono la precedenza anche se il riordino li colloca sopra la riga attiva.

Il percorso **Precedente** usa lo storico di Oto. **Ripeti tutto** torna all’inizio della sequenza mescolata senza rimettere in attesa le aggiunte già riprodotte. La ripetizione del singolo brano conserva il percorso automatico di Oto. Le due liste usate dalla persistenza nativa conservano il tipo di occorrenza. Le code già salvate nella forma originale sono leggibili dalla patch. Disattivare la modalità casuale in Oto chiude la sessione prioritaria corrente.

## Last.fm

Apri **Impostazioni → Riproduzione → Audio → Last.fm → Collega account**. **Last.fm** è una pagina dedicata e il pulsante Indietro riporta ad **Audio**. Inserisci l’e-mail o il nome utente e la password di Last.fm, oltre alla chiave e al segreto della tua applicazione API. Tocca **Accedi**, poi attiva **Scrobbling**. L’accesso diretto usa `auth.getMobileSession` via HTTPS e salva la sessione con il nome utente restituito da Last.fm. La password resta in memoria durante la richiesta. L’API key, il segreto e la sessione locale sono cifrati con Android Keystore. [Accesso mobile Last.fm](https://www.last.fm/api/show/auth.getMobileSession) · [Creazione account API](https://www.last.fm/api/account/create)

Il pulsante **Browser** offre il collegamento con `auth.getToken`, autorizzazione nel browser e `auth.getSession`. Il token di autorizzazione resta in memoria durante il collegamento. [Autenticazione Last.fm](https://www.last.fm/pt/api/authspec)

Le opzioni aggiuntive includono il brano in riproduzione, la sincronizzazione dei preferiti, la durata minima e le soglie in percentuale e secondi. Le soglie rispettano il minimo richiesto da Last.fm. Puoi attivare la pulizia dei metadati, applicare una regex, estrarre artista e titolo dal titolo del brano e cercare l’album mancante su Last.fm. [Specifiche di scrobbling](https://www.last.fm/es/api/scrobbling) · [Brano in riproduzione](https://www.last.fm/pt/api/show/track.updateNowPlaying) · [Informazioni sul brano](https://www.last.fm/it/api/show/track.getInfo)

La coda persistente conserva i brani qualificati nell’ordine di arrivo e li associa all’account e alla sua chiave API. Gli errori temporanei sono ritentati in background. Scollegare o sospendere lo scrobbling sospende gli invii. Gli elementi in attesa riprendono con lo stesso account, la stessa chiave API e lo scrobbling attivo. [Specifiche di scrobbling](https://www.last.fm/es/api/scrobbling) · [track.scrobble](https://www.last.fm/ja/api/show/track.scrobble)

Le opzioni di Last.fm sono state confrontate con la patch Scrobbling per YouTube Music nel bundle ufficiale Morphe Patches 2.5.0. L’implementazione usa codice proprio e credenziali configurate dall’utente. La licenza e l’attribuzione del template sono in [LICENSE](LICENSE) e [NOTICE](NOTICE). [Patch Scrobbling di Morphe per YouTube Music](https://github.com/MorpheApp/morphe-patches/pull/1856/files)

## Verifica

| Controllo | Risultato |
| --- | --- |
| Identità input | SHA-256 APKM `bb01ef8ee44ed3ff77036a1c819c23315331c25f8827076f2f27b8ac8ef6e25e`. SHA-256 del base APK `0afb5611ab5fcb10513f34d0691b6f636d57110b998d59e38f7dc32f7fb82cd1`. |
| Analisi input | Manifest, tabella risorse, `classes.dex` e `classes2.dex` ispezionati fuori dal progetto. I fingerprint verificano descrittori, riferimenti e cardinalità dei punti di inserimento. |
| Test automatizzati | 168 asserzioni JVM, comprese le corrispondenze titolo e artista, le tracce assenti e l’ordine della tracklist. Il test di riavvio Last.fm riapre un archivio di test e verifica l’isolamento per account. |
| Applicazione APKM | Morphe e Android SDK hanno verificato le patch singole e la copia con tutte e tre le patch e package separato. Rapporti JSON e log in `$work`. |
| Dispositivo | La copia con package separato è stata installata e avviata su Android. |
| Account Last.fm reale | Il test di collegamento con credenziali reali rimane da eseguire. I test automatizzati usano un server finto. |

Sulla copia Android verifica l’avvio e ripeti questi scenari con file locali.

1. Inizia con A in riproduzione e B, C, D fra le canzoni successive. Aggiungi X e Y. Verifica A → X → Y → B → C → D. Aggiungi Z mentre suona Y e verifica che preceda B.
2. Ripeti dopo il precaricamento di B, con gapless e crossfade disattivati e poi nelle rispettive configurazioni attive. Prova il riordino, la rimozione, «Riproduci dopo», due pressioni di «Successivo», «Precedente», le modalità di ripetizione, i duplicati, la fine della sequenza e il ripristino dopo riavvio.
3. Collega l’account Last.fm su Android. Prova una traccia breve, una traccia con pause e seek e due ascolti della stessa traccia. Riproduci oltre soglia senza rete, riavvia Oto e riconnetti la rete. Verifica attività e timestamp nell’account configurato.
