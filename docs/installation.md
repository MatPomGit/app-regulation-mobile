# Instalacja środowiska deweloperskiego

Użyj zatwierdzonego SHA repozytorium, JDK 17, Gradle 9.6.0 i Android SDK Platform 37.0. Ustaw ANDROID_HOME na lokalne SDK. Nie zapisuj `local.properties`, kluczy podpisu ani danych w Git.

```bash
cd android
gradle --no-daemon :app:testCoreDebugUnitTest :app:lintCoreDebug :app:assembleCoreDebug
```

Pozostałe warianty: Facial, Bilateral, EmbodiedAr, Eeg. Pakiety debug są wyłącznie do kontrolowanego testowania; brak zatwierdzonego wydania. Instalacja na urządzeniu: NOT_RUN.

Przed kompilacją przygotuj lokalną zależność z katalogu `android/`:

```bash
git clone https://github.com/MatPomGit/lib-adapt.git .dependencies/lib-adapt
git -C .dependencies/lib-adapt checkout --detach dc1602097b4feaf5f9cf9b103a18013ab787c746
(cd .dependencies/lib-adapt && gradle --no-daemon test publishMavenJavaPublicationToBuildRepository)
```

Also prepare the bilateral stereo dependency from `android/`:

```bash
git clone https://github.com/MatPomGit/lib-audio.git .dependencies/lib-audio
git -C .dependencies/lib-audio checkout --detach 2d2f9c794ac2393f698ad88ba26a89e7e1d3e6a3
(cd .dependencies/lib-audio && gradle --no-daemon test publishMavenJavaPublicationToBuildRepository)
```

## Obtainium (planowany kanał testów własnych)

Repozytorium: https://github.com/MatPomGit/app-regulation-mobile.
Po odbiorze wydania włącz Include pre-releases w Obtainium i zaimportuj
`obtainium.json` z pakietu albo dodaj każdy wariant osobno (filtr APK):

| Wariant | Filtr |
| --- | --- |
| Podstawowy | `^regulation-mobile-core\.apk$` |
| Mimika | `^regulation-mobile-facial\.apk$` |
| Dźwięk | `^regulation-mobile-bilateral\.apk$` |
| Ruch i AR | `^regulation-mobile-embodiedar\.apk$` |
| EEG | `^regulation-mobile-eeg\.apk$` |

### Przygotowanie podpisanego kompletu lokalnie

Na zaufanym stanowisku Linux z JDK 17, Gradle 9.6.0 i SDK 37.0.
Użyj istniejącego klucza wydawniczego; ustaw w bezpiecznym środowisku
`ARC_ADHD_KEYSTORE_PATH`, `ARC_ADHD_KEY_ALIAS`,
`ARC_ADHD_STORE_PASSWORD`, `ARC_ADHD_KEY_PASSWORD`.
Zapisz certyfikat publiczny i zabezpiecz kopię klucza poza Git.
Nie zmieniaj klucza pomiędzy aktualizacjami. Z katalogu głównego repo:

```bash
python scripts/prepare_obtainium.py \
  --version-code 2 --version-name 0.1.0-rc.1 \
  --certificate-sha256 "$CERT_SHA256" \
  --build-tools "$ANDROID_HOME/build-tools/$BUILD_TOOLS_VERSION" \
  --output dist/0.1.0-rc.1
```

Wybierz każdorazowo większy versionCode i nowy numer RC.
Skrypt pobiera przypięte biblioteki, kompiluje, testuje, weryfikuje
tożsamość i podpis wszystkich pięciu APK i przygotowuje sumy oraz konfigurację.
Nie wysyła plików do GitHub. Po testach instalacji i aktualizacji na telefonie,
audycie wydania i osobnym odbiorze opublikuj komplet jako jeden prerelease
`v0.1.0-rc.1` z dokładnego SHA. Nie nadpisuj istniejących wydań.
Status: HOLD do potwierdzenia wymagań z [reguł wydawania](releases.md).
Nie jest to dopuszczenie do badań na uczestnikach ani do zastosowania klinicznego.
