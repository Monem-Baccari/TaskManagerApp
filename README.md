# NotiNote - TaskManagerApp

Application Android de gestion de taches (to-do) avec :
- stockage local via Room,
- authentification Google via Firebase Auth,
- synchronisation cloud via Firestore/Storage,
- sauvegarde JSON sur Google Drive (API REST).

## 1) Fonctionnalites principales

- Creation, modification, suppression logique et restauration de taches.
- Priorites, categories, date d'echeance, recurrence.
- Sous-taches (serialisees en JSON).
- Pieces jointes sur les taches.
- Notifications de rappel via `ReminderReceiver`.
- Synchronisation des taches avec Firebase.
- Import/export JSON sur Google Drive.

## 2) Prerequis

- Windows 10/11, Linux ou macOS
- Android Studio recent (version supportant AGP 8.13.x)
- JDK 11
- Android SDK installe (minSdk 24, target/compileSdk 36)
- Compte Google + projet Firebase
- (Optionnel) Emulateur Android ou appareil physique

Versions detectees dans le projet :
- Gradle Wrapper: `8.13`
- Android Gradle Plugin: `8.13.2`
- Kotlin: `2.0.21`

## 3) Dependances necessaires

Le projet utilise un **Version Catalog** (`gradle/libs.versions.toml`) et les dependances sont declarees dans `app/build.gradle.kts`.

### Plugins Gradle

- `com.android.application` (AGP `8.13.2`)
- `org.jetbrains.kotlin.android` (Kotlin `2.0.21`)
- `org.jetbrains.kotlin.plugin.compose`
- `kotlin-kapt` (annotation processing Room)
- `com.google.gms.google-services` (Firebase)

### Bibliotheques principales

- **AndroidX/Compose**
  - `androidx.core:core-ktx`
  - `androidx.appcompat:appcompat`
  - `com.google.android.material:material`
  - `androidx.recyclerview:recyclerview`
  - `androidx.compose` (BOM + UI + Material3)
  - `androidx.core:core-splashscreen`
- **Base locale**
  - `androidx.room:room-runtime`
  - `androidx.room:room-ktx`
  - `androidx.room:room-compiler` (via `kapt`)
- **Data**
  - `com.google.code.gson:gson`
- **Cloud / Auth**
  - `com.google.firebase:firebase-auth-ktx`
  - `com.google.firebase:firebase-firestore-ktx`
  - `com.google.firebase:firebase-storage-ktx`
  - `com.google.firebase:firebase-bom`
  - `com.google.android.gms:play-services-auth`
- **Reseau**
  - `com.squareup.okhttp3:okhttp`
- **Tests**
  - `junit:junit`
  - `androidx.test.ext:junit`
  - `androidx.test.espresso:espresso-core`

### Installer/mettre a jour automatiquement les dependances

Depuis le dossier `TaskManagerApp` :

```powershell
.\gradlew.bat --refresh-dependencies
```

Puis synchroniser dans Android Studio si necessaire.

## 4) Installation

### Option A - Android Studio (recommande)

1. Cloner ou copier le projet.
2. Ouvrir le dossier `TaskManagerApp` (celui qui contient `settings.gradle.kts`).
3. Laisser Android Studio synchroniser Gradle.
4. Verifier que le SDK Android est bien configure.

### Option B - Ligne de commande

Depuis le dossier `TaskManagerApp` :

```powershell
.\gradlew.bat tasks
```

Si la commande liste correctement les taches Gradle, l'installation est OK.

## 5) Configuration

### 5.1 Android SDK local

Le fichier `local.properties` doit pointer vers votre SDK Android local :

```properties
sdk.dir=C\:\\Users\\<VOTRE_UTILISATEUR>\\AppData\\Local\\Android\\Sdk
```

Ce fichier est local a chaque machine.

### 5.2 Firebase (obligatoire pour Auth/Firestore/Storage)

1. Creer un projet sur [Firebase Console](https://console.firebase.google.com/).
2. Ajouter une application Android avec l'ID :
   - `com.example.taskmanagerapp`
3. Telecharger `google-services.json`.
4. Placer le fichier dans :
   - `app/google-services.json`
5. Activer les services utilises :
   - Authentication -> Google Sign-In
   - Firestore Database
   - Cloud Storage

### 5.3 Configuration Google Sign-In

Dans Firebase/Google Cloud :
- verifier la cle SHA-1 (et SHA-256 recommande) de l'application,
- verifier que `default_web_client_id` est correctement genere dans les ressources.

Sans cette etape, la connexion Google peut echouer.

### 5.4 Permissions Android

Le manifeste declare notamment :
- `INTERNET`
- `POST_NOTIFICATIONS`
- `SCHEDULE_EXACT_ALARM`
- `USE_EXACT_ALARM`

Sur Android 13+, accepter la permission de notification a l'execution.

## 6) Execution de l'application

### Depuis Android Studio

1. Lancer un emulateur ou connecter un appareil.
2. Selectionner le module `app`.
3. Cliquer sur **Run**.

### Depuis terminal

```powershell
.\gradlew.bat :app:installDebug
```

Puis lancer l'application sur l'appareil.

## 7) Tests

Le projet contient des tests d'exemple :
- unitaires : `app/src/test/...`
- instrumentes : `app/src/androidTest/...`

### Executer les tests unitaires

```powershell
.\gradlew.bat testDebugUnitTest
```

### Executer les tests instrumentes

Necessite un emulateur/appareil connecte :

```powershell
.\gradlew.bat connectedDebugAndroidTest
```

## 8) Build et artefacts

### APK debug

```powershell
.\gradlew.bat :app:assembleDebug
```

APK genere dans :
- `app/build/outputs/apk/debug/`

### APK release

```powershell
.\gradlew.bat :app:assembleRelease
```

> Important : pour une vraie release, configurer la signature (`signingConfig`) et la securite de publication.

## 9) Architecture (vue rapide)

- `Task`, `SubTask` : modeles metier.
- `TaskDao`, `TaskDatabase` : persistance locale Room.
- `MainActivity`, `LoginActivity`, `SplashActivity`, `TaskAdapter` : couche UI.
- `FirebaseService` : Auth + Firestore + Storage.
- `DriveSyncManager` : interaction Google Drive via REST.
- `ReminderReceiver` : notifications de rappel.

## 10) Depannage

- **Erreur Gradle/JDK** : verifier JDK 11 et re-sync Gradle.
- **Erreur Firebase/Google Sign-In** :
  - verifier `google-services.json`,
  - verifier SHA-1/SHA-256 du package `com.example.taskmanagerapp`,
  - verifier le projet Firebase associe.
- **Tests instrumentes ne se lancent pas** :
  - verifier qu'un appareil/emulateur est actif,
  - verifier les permissions et API level.
- **Notifications absentes** :
  - verifier permission notification (Android 13+),
  - verifier alarmes exactes/autorisations constructeur.

## 11) Bonnes pratiques Git

- Ne pas versionner de secrets.
- Eviter de commiter les fichiers locaux machine.
- Conserver `local.properties` hors depots publics si necessaire.


