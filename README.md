# Code

Assistant personnel IA natif Android (Kotlin, Jetpack Compose, Material 3), vocal et écrit, 100 % côté téléphone.

## Construction

- **Version de Gradle** : `9.3.1` (voir `gradle/wrapper/gradle-wrapper.properties`)
- **Plugin Android Gradle (AGP)** : `9.1.1`
- **Kotlin** : `2.4.21`
- **minSdk** : `26` / **targetSdk** : `37`
- **Identifiant de l'application (`applicationId`)** : `com.lemillion.code`

Le projet compile sans fichier secret sur un serveur CI vierge via :

```bash
./gradlew :app:assembleDebug
```

Tests unitaires locaux :

```bash
./gradlew :app:testDebugUnitTest
```

## GitHub Actions

Le workflow `.github/workflows/android-build.yml` se déclenche automatiquement à chaque `push` ou `pull_request` sur `main`/`master` (et manuellement via l'onglet **Actions > Build Android (Code) > Run workflow**).

- Il lance les tests unitaires (`:app:testDebugUnitTest`), compile l'APK Debug (`:app:assembleDebug`) et le publie en artefact téléchargeable (`code-debug-apk`).
- Sur chaque exécution hors pull request, il décode `release-key.base64`, vérifie son empreinte SHA-256 attendue, puis génère et publie les builds Release signés (`app/build/outputs/apk/release/*.apk` et `.aab`).


## Sécurité et confidentialité

- Aucune clé API n'est présente dans le code source, les ressources ou `BuildConfig`. Les clés (Gemini, Tavily, Firecrawl) sont saisies par l'utilisateur et chiffrées localement avec **Android Keystore (AES-256-GCM)**.
- Trafic en clair désactivé (`android:usesCleartextTraffic="false"`).
- Sauvegarde cloud désactivée (`allowBackup="false"`).
- Aucune écoute vocale ne peut être démarrée par une autre application : les Intents externes (`ACTION_ASSIST`, `ACTION_VOICE_COMMAND` ou extras tiers) ouvrent uniquement l'application micro éteint. Seuls les composants internes de confiance (session `VoiceInteractionSession`, widget, tuile rapide et notification de brief via l'activité non exportée `InternalLaunchActivity` et des `PendingIntent` immuables) peuvent déclencher un raccourci.
- Confirmation à l'écran obligatoire avant tout appel, SMS, WhatsApp, geste sensible ou ouverture des réglages de sécurité.
- Le service d'accessibilité **Contrôle de Code** est désactivé par défaut et bloque la lecture/saisie sur tout champ sensible (mot de passe, PIN, OTP, carte bancaire, IBAN).
- Protection SSRF sur `read_page` (seules les adresses publiques `http://` et `https://` sont autorisées).
- Tout contenu web ou écran injecté dans Gemini est encadré comme donnée non fiable (`<untrusted_web_data>` / `<screen_data>`).
- Le journal des actions supprime tout contenu d'écran, texte de message et numéro de téléphone complet, et purge automatiquement les entrées de plus de 30 jours.
- Le bouton **Réglages > Confidentialité > Effacer toutes mes données** efface les clés API, souvenirs, fichiers/notes, tâches, conversations et le journal des actions après confirmation.
- Notifications permanentes visibles pendant une session vocale active et pendant le mode agent (avec bouton **STOP**).

### Composants exportés du manifeste

| Composant | Raison de `android:exported="true"` | Protection |
| --- | --- | --- |
| `.MainActivity` | Point d'entrée de l'icône du lanceur Android (`MAIN` / `LAUNCHER`). | Aucun extra externe n'est lu ; le micro reste éteint sur tout Intent externe. |
| `.assistant.CodeVoiceInteractionService` | Exigé par Android pour déclarer l'assistant numérique par défaut. | `android.permission.BIND_VOICE_INTERACTION` |
| `.assistant.CodeVoiceInteractionSessionService` | Exigé par Android pour créer la session de l'assistant système. | `android.permission.BIND_VOICE_INTERACTION` |
| `.tile.CodeTileService` | Exigé par Android pour la tuile de réglages rapides (`QS_TILE`). | `android.permission.BIND_QUICK_SETTINGS_TILE` |
| `.widget.CodeWidgetProvider` | Exigé par Android pour recevoir `APPWIDGET_UPDATE` du lanceur. | Utilise uniquement des `PendingIntent` immuables vers `InternalLaunchActivity` (non exportée). |

Tous les autres composants (`InternalLaunchActivity`, `VoiceSessionService`, `AgentOverlayService`, `CodeAccessibilityService`, `CodeRecognitionService`, `ReminderReceiver`) sont en `android:exported="false"`.

## Feuille de route (4 phases — terminées)

1. **Phase 1 (terminée)** : Identité visuelle (Nuit / Lin / Automatique, accents, typographie Fraunces + Plus Jakarta Sans), sphère de particules 3D interactive, navigation 4 onglets, accueil en 4 étapes, réglages complets, clé chiffrée Android Keystore, historique et discussion écrite avec Gemini (repli automatique et gestion d'erreurs en français).
2. **Phase 2 (terminée)** : Conversation vocale Gemini Live (WebSocket PCM 16 kHz / 24 kHz, annulation d'écho, interruption, transcription), service au premier plan visible, 23 outils sans accessibilité, cartes d'action et confirmations à l'écran.
3. **Phase 3 (terminée)** : Onglets **Aujourd'hui** (brief du matin avec lecture vocale TTS, graphique 5 jours, tâches, rappels locaux et programmation quotidienne), **Mémoire** (catégories, recherche, ajout/édition/suppression, export/import JSON) et **Fichiers** (recherche, création, édition, partage, suppression). Recherche web multi-fournisseurs (ancrage Google Search, Tavily, Firecrawl, repli Wikipédia FR + Google News RSS), météo Open-Meteo et recherche sur les réseaux sociaux.
4. **Phase 4 (terminée)** : Service d'accessibilité **Contrôle de Code** (désactivé par défaut), mode agent (max 25 étapes, bulle flottante **STOP**), écran **Contrôle du téléphone** avec état réel des permissions, guide APK Android 13+ et journal des actions, service **Assistant par défaut**, **widget d'accueil** et **tuile de réglages rapides**, ainsi que tests unitaires locaux.
