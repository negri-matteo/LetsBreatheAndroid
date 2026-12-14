# Let's Breathe per Android

Versione Android di [Let's Breathe](https://github.com/negri-matteo/LetsBreathe): esercizi di respirazione guidata e allenamento dell'apnea statica a secco. Kotlin e Jetpack Compose, stessi colori e stesso tema scuro dell'app iPhone 1.1.

> [!WARNING]
> **Mai in acqua, mai da soli.** Trattenere il respiro può far perdere conoscenza senza preavviso. L'app è pensata solo per allenamenti a secco, da seduti o sdraiati, con qualcuno vicino. Non è un dispositivo medico.

## Funzionalità

- **Respira**: timer a quattro fasi (inspira, trattieni, espira, trattieni), cinque timer pronti (Calm, Focus, Relax, Energy, Sleep), modelli rapidi e timer personalizzati. Suoni generati in tempo reale, beep a ogni secondo e vibrazione al cambio fase. Le sessioni di almeno 20 secondi finiscono nello storico, anche se interrotte.
- **Apnea**: cronometro a un tocco, tempo da battere, recupero tra i tentativi, segnale quando superi il tentativo precedente, salvataggio della sessione.
- **Storico**: apnea e respirazione con grafici e dettaglio. Tag colorati (crea, rinomina, ricolora, elimina), una nota per sessione, selezione multipla, esportazione CSV con tag e note (salva in un file o condividi).
- **Info**: sicurezza, lingua italiano/inglese, gestione dei tag, eliminazione dello storico, privacy e assistenza.
- Avviso di sicurezza da accettare al primo avvio.

Il battito cardiaco da Apple Watch non c'è: su Android si potrà aggiungere in futuro con Health Connect.

## Privacy

Tutti i dati restano sul dispositivo. L'app non chiede il permesso di accedere a Internet, non ha account, pubblicità o analisi, e il backup nel cloud è disattivato. I dati escono dal telefono solo quando esporti il CSV.

## Compilare

Serve Android Studio (porta con sé JDK e SDK).

1. Apri questa cartella in Android Studio e attendi la sincronizzazione di Gradle.
2. Avvia la configurazione **app** su un emulatore o un telefono.

Da terminale, con il JDK di Android Studio:

```bash
export JAVA_HOME="/Applications/Android Studio.app/Contents/jbr/Contents/Home"
./gradlew assembleDebug
```

L'APK di debug è in `app/build/outputs/apk/debug/app-debug.apk`. Serve per sviluppare, ma con Compose è molto più lento: per provare l'app sul telefono usa la versione release, ottimizzata con R8 e firmata con la chiave di debug (va bene solo per i propri dispositivi, non per il Play Store):

```bash
./gradlew assembleRelease
adb install -r app/build/outputs/apk/release/app-release.apk
```

| | Versione |
|---|---|
| Android minimo | 8.0 (API 26) |
| compileSdk / targetSdk | 37.1 / 37 |
| Android Gradle Plugin | 9.5.3 |
| Gradle | 9.9.4 |

## Struttura

```
app/src/main/java/io/github/negrimatteo/letsbreathe/
  MainActivity.kt     Schede, splash e consenso iniziale
  BreathingScreen.kt  Timer di respirazione, elenco ed editor dei timer
  ApneaScreen.kt      Cronometro di apnea
  HistoryScreen.kt    Storico, dettagli ed esportazione
  TagViews.kt         Tag e note
  AboutScreen.kt      Informazioni, avvertenze e testi legali
  Engines.kt          Motori delle sessioni e stato dell'app
  Model.kt            Modello dati, salvataggio ed esportazione CSV
  Audio.kt            Suoni e vibrazione
  Charts.kt           Grafici disegnati a mano
  Theme.kt, Controls.kt, Lang.kt  Tema, componenti e lingua
```

## Licenza

MIT. Vedi [LICENSE](LICENSE).
