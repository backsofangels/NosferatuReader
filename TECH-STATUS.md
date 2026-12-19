# TECH-STATUS

Data: 2026-12-19

Stato tecnico di `nosferatu-launcher`, verificato sul codice. Per le regole di lavoro e i dettagli vedi [CLAUDE.md](CLAUDE.md).

## Sintesi

- App Android single-module (`:app`): Kotlin, Jetpack Compose, Room, minSdk 25. DI manuale in `NosferatuApp`, niente Hilt/Koin.
- Un solo lettore: Readium (`ReaderActivity`, toolkit 3.1.2). MuPDF (modulo `:lib` e `NosferatuDocumentActivity`) è stato rimosso: su un Nexus 7 il reflow di Lovecraft impiegava 13,7 s.
- Solo EPUB: `EbookFormat` contiene anche PDF e CBZ, ma non hanno `ParserStrategy` e lo scanner li salta.
- Scanner in stile Kobo: legge solo i file direttamente nella cartella root scelta, senza sottocartelle.
- Progetto in sviluppo: Room a versione 5 con `fallbackToDestructiveMigration(true)`; i bump di schema che azzerano la libreria sono accettati.

## Flusso dati

- Sync: `LibraryViewModel.scanBooks()` → `LibraryRepository.syncLibrary()` → `removeDuplicateBooks()` → `LibraryScanner.scanDirectory()` → `BookParser.parseMetadata()` (l'`EpubParser` legge lo zip una volta e restituisce anche il TOC) → `BookDao.insertBook()` → `TocDao.replaceForBook()` → pulizia degli orfani (righe, TOC e copertine).
- Apertura: `MainActivity.openBook()` avvia `ReaderActivity` con `BOOK_PATH`, `BOOK_ID`, `BOOK_TITLE`, `LAST_LOCATION_JSON`. Il locator viene salvato in `onStop()` tramite `LibraryViewModel.saveBookPosition`.
- Impostazioni: `LibraryConfig` (SharedPreferences `library_prefs`) con stato osservabile per Compose.

## Prestazioni del lettore (Nexus 7, 1 GB RAM, Lovecraft 2,7 MB)

- Con meno di 1,5 GB di RAM il lettore usa la modalità lean: publisher styles disattivati, niente bold, niente Literata.
- `ManifestCache` salva il manifest Readium già analizzato in `cacheDir/readium_manifests/` (chiave: path, invalidata da size/mtime). `pub_open` passa da ~2,0 s a ~0,7 s e l'avvio completo da ~3,9 s a ~2,2 s.
- Il cambio pagina è fluido (circa 7 frame, il peggiore 40 ms). Il costo sta nell'apertura: `commitNow` del fragment Readium (~1,4 s sul main thread) e primo paint.
- Restano: il warning `tile memory limits exceeded` di Chromium (il contenuto si disegna comunque), `System.gc()` + `Thread.sleep(50)` in `openPublication`, e il lavoro a ogni cambio pagina nel main thread (`updateBookmarkIcon`, `updateTocSelection`).

## Test

- Unit test JVM/Robolectric in `app/src/test`: 31 test in 12 classi, tutti verdi all'ultima esecuzione (`.\gradlew.bat :app:testDebugUnitTest`).
- Test strumentati in `app/src/androidTest` (non eseguiti in CI). `ReaderNavigatorSimulatedTest` controlla il testo di `immersive_header_title`, ma `ReaderActivity` non lo imposta più (le righe sono commentate), quindi i test fallirebbero.
- Manca un test end-to-end di `syncLibrary()` con un EPUB reale.

## Debito tecnico e rischi

1. Migrazioni Room distruttive (accettate in sviluppo, da rivedere prima del rilascio).
2. `LibraryConfig` istanziato in più punti: `MainActivity` usa l'istanza di `NosferatuApp`, ma `ReaderActivity` e `ReaderSettingsBottomSheet` ne creano di proprie, ognuna con il proprio stato.
3. Permessi storage (`MANAGE_EXTERNAL_STORAGE` più i legacy): serve una UX chiara.
4. Iniezione CSS/font in `ReaderActivity` e `ThemeAwareCssInjector` via reflection: fragile.
5. Stringhe italiane fisse nel codice: localizzazione bloccata.
6. Flag di debug attivi: `WebView.setWebContentsDebuggingEnabled(true)` e `android:debuggable="true"`. Da togliere prima del rilascio.
7. `app/proguard-rules.pro` dichiarato ma assente (la minificazione è disattivata).
8. CI: costruisce solo la release e non esegue i test.
9. Licenza incoerente: `README.md` dice Apache-2.0, `LICENSE` e l'header di `NosferatuApp.kt` parlano di AGPL-3.0.
10. Ancora aperti dalla revisione delle inefficienze (`PLAN.md`): copertine decodificate a piena risoluzione, lavoro di ricomposizione in `MainActivity`.
11. Le posizioni salvate dal vecchio lettore MuPDF sono numeri di pagina, non locator Readium.

## Controllo manuale rapido

```powershell
.\gradlew.bat assembleDebug
.\gradlew.bat :app:testDebugUnitTest --console=plain
```

- Sync dalla UI: i libri compaiono una volta sola e `toc_entries` si popola.
- Apertura di un libro: `ReaderActivity` parte, il log mostra `manifest cache HIT` dalla seconda apertura, la posizione si ripristina dopo l'uscita.
- Tag di log utili: `LibraryRepository`, `ReaderActivity`, `BookParser`.
