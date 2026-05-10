Guide rapide : Configurer Google Drive API pour l'app Android

1) Créer un projet Google Cloud
- Ouvrez https://console.cloud.google.com
- Créez un nouveau projet ou sélectionnez un projet existant.

2) Activer l'API Google Drive
- Dans le menu API & Services > Bibliothèque, recherchez "Google Drive API" et activez-la pour le projet.

3) Écran de consentement OAuth
- Dans API & Services > Écran de consentement, configurez l'écran (externe ou interne selon l'usage).
- Remplissez les informations d'application (nom, email, logo si besoin) et ajoutez les scopes :
  - `.../auth/drive.file` (Drive file scope)

4) Créer les identifiants OAuth pour Android
- Allez dans API & Services > Identifiants > Créer des identifiants > ID client OAuth.
- Choisissez "Application Android" comme type.
- Entrez le nom du package : `com.example.taskmanagerapp` (vérifiez dans `app/build.gradle.kts` -> `applicationId`).
- Fournissez l'empreinte SHA-1 de votre clé de signature (debug ou release).

Comment obtenir la SHA-1 debug (Windows PowerShell)
```powershell
# depuis le répertoire du SDK Android (ou avec keytool visible):
& "$env:JAVA_HOME\bin\keytool.exe" -list -v -alias androiddebugkey -keystore "$env:USERPROFILE\.android\debug.keystore" -storepass android -keypass android
```

Copiez la valeur `SHA1` et collez-la dans la console Google Cloud.

5) Télécharger `google-services.json`
- Après création, si vous avez lié Firebase ou créé un identifiant qui fournit un `google-services.json`, téléchargez-le et placez-le dans le dossier `app/` du projet.
- Vérifiez que le `package_name` dans `google-services.json` correspond à `com.example.taskmanagerapp`.

6) Débogage & test
- Rebuild le projet :
```powershell
.\gradlew.bat clean assembleDebug
```
- Installez l'APK sur un appareil connecté ou émulateur, puis testez le bouton "Synchroniser".

Notes importantes
- Assurez-vous d'ajouter la même SHA-1 pour la clé que vous utiliserez (debug vs release).
- Si l'authentification échoue, vérifiez la console Google Cloud pour les erreurs et que l'écran de consentement est publié (si scope externe et comptes non testeurs).
- Le code du projet utilise la portée `drive.file` (accès uniquement aux fichiers créés par l'app) et stocke un fichier JSON unique nommé `taskmanager_data.json`.

Si vous voulez, je peux :
- Générer pas-à-pas les commandes exactes pour obtenir la SHA-1 sur votre machine, ou
- Vous guider pour vérifier que le `google-services.json` présent dans `app/` correspond au bon projet et SHA-1.
