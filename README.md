# Stoppa

**Bloqueur de distractions pour rester concentré.** Application Android gratuite, illimitée, sans
publicité, sans abonnement, sans achat et sans compte. Toutes les fonctions sont disponibles pour
tout le monde. Aucune donnée ne quitte le téléphone.

- Téléchargement : [dernière release](https://github.com/valtapp/Stoppa/releases/latest)
- Fichier de version : [`stoppa-release.json`](stoppa-release.json)
- Application Android native (Kotlin), Android 8.0 minimum (API 26), cible API 34.

## Fonctionnalités

- **Bloquer des applis** : cochez les applis à bloquer dans un profil (réseaux sociaux, jeux, etc.).
  Le blocage utilise le service d'accessibilité Android ; Stoppa explique à quoi il sert et ouvre
  directement le bon écran de réglage.
- **Bloquer des sites** : liste noire, liste blanche (seuls les sites autorisés passent), mots-clés
  bloqués (adresse ou titre de la page) et filtre « contenu adulte » (domaines connus + mots-clés
  adultes). Fonctionne dans les navigateurs (Chrome, Firefox, Brave, Samsung Internet, Opera, Edge,
  DuckDuckGo…) grâce à la lecture de l'adresse et du titre affichés.
- **Temps d'écran** : suivi du temps par appli (accès à l'usage), limites par appli (temps maximal
  par jour, temps maximal d'affilé, nombre d'ouvertures par jour), graphique des 7 derniers jours.
- **Plannings automatiques** : heures (avec passage de minuit), jours de la semaine, dates précises
  (examens, vacances), lieu / réseau Wi-Fi (seulement sur certains Wi-Fi, ou sauf sur certains).
- **Mode strict** : impossible d'arrêter le blocage avant la fin. Pendant la session, Stoppa
  verrouille ses réglages, bloque l'accès aux Paramètres Android et à l'installateur d'applis,
  empêche sa désinstallation via la protection administrateur Android et se relance tout seul
  (service au premier plan, redémarrage, retour depuis les applis récentes).
- **Profils** : Travail, Étude, Nuit sont fournis, et vous pouvez en créer autant que vous voulez
  (renommer, supprimer par appui long).
- **Statistiques** : temps d'écran du jour, 7 derniers jours, temps par appli, nombre de blocages
  et applis/pages les plus bloquées.
- **Réglages Android directs** : chaque bouton ouvre la page précise du téléphone :
  - service d'accessibilité : `android.settings.ACCESSIBILITY_DETAILS_SETTINGS` avec le composant
    Stoppa sur Android 13+, sinon `Settings.ACTION_ACCESSIBILITY_SETTINGS` ;
  - accès à l'usage : `Settings.ACTION_USAGE_ACCESS_SETTINGS` avec `package:` ;
  - superposition : `Settings.ACTION_MANAGE_OVERLAY_PERMISSION` avec `package:` ;
  - batterie : `Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS` avec `package:` (secours :
    `ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS`) ;
  - notifications : `Settings.ACTION_APP_NOTIFICATION_SETTINGS` avec l'extra de l'appli ;
  - localisation (nom du Wi-Fi) : `Settings.ACTION_LOCATION_SOURCE_SETTINGS` ;
  - fiche de l'appli : `Settings.ACTION_APPLICATION_DETAILS_SETTINGS` avec `package:`.
  Chaque intent a un repli si le fabriquant ne fournit pas la page exacte.

## Limites connues d'Android

- Le blocage des sites dépend de ce que le navigateur expose au service d'accessibilité. En
  navigation privée ou dans les navigateurs qui masquent l'adresse, la détection peut échouer :
  bloquez alors l'appli du navigateur ou ajoutez l'appli concernée.
- Le filtre adulte et les mots-clés sont une aide, pas une garantie à 100 %.
- Un utilisateur avancé peut toujours contourner un service d'accessibilité (mode sans échec,
  certains écrans système). Le mode strict fait le maximum de ce qu'Android autorise sans root.

## Compiler

Prérequis : JDK 17, SDK Android (plateforme 34, build-tools 34.0.0), Gradle 8.7.

```bash
echo "sdk.dir=/chemin/vers/Android/Sdk" > local.properties
gradle testDebugUnitTest assembleRelease
```

L'APK signé est produit dans `app/build/outputs/apk/release/app-release.apk`.

## Signature et publication

- Clé de signature propre à Stoppa : `keystore/stoppa-release.jks`, alias `stoppa`.
  Mot de passe du magasin et de la clé : `stoppa-release-2026` (déclaré dans `app/build.gradle.kts`).
  Empreinte SHA-256 du certificat :
  `86:B5:EF:F7:BB:35:81:37:B9:98:B8:11:6C:34:DB:1C:CA:90:F1:1F:69:DD:A6:8B:56:AC:3F:0B:33:8D:52:5B`.
  Cette clé est volontairement dans le dépôt pour que GitHub Actions puisse signer chaque version
  avec la même clé, sans secret supplémentaire. Ne l'utilisez pas pour une autre application.
- Publication automatique : le workflow `.github/workflows/build-release.yml` se lance à chaque
  poussée sur `main`. Il lance les tests, construit l'APK release signé, vérifie que les schémas
  de signature v1, v2 et v3 sont actifs et que l'APK est aligné (`zipalign`), crée (ou met à jour) la
  release GitHub `v<version>` avec l'asset `Stoppa-<version>-android.apk`, puis réécrit
  `stoppa-release.json` (version, versionCode, URL, taille, sha256, empreinte du signataire, date)
  et le pousse sur `main`.
- Signature : les schémas v1 (JAR), v2 et v3 sont activés dans `app/build.gradle.kts`
  (`enableV1Signing`, `enableV2Signing`, `enableV3Signing`). Le v1 est nécessaire sur certains
  téléphones Xiaomi / HyperOS qui refusent un APK signé seulement en v2.
- Publier une nouvelle version : changez `versionName` et `versionCode` dans
  `app/build.gradle.kts`, puis poussez sur `main`.

## Structure

```
app/src/main/java/fr/valtapp/stoppa/
  App.kt                     canaux de notification
  data/Models.kt             profils, plannings, événements
  data/StoppaStore.kt        stockage SQLite local + formatage
  engine/BlockEngine.kt      décision de blocage (session, plannings, profils, limites)
  engine/ScheduleEngine.kt   évaluation des plannings (heures, jours, dates, Wi-Fi)
  engine/SiteRules.kt        domaines, listes blanches/noires, mots-clés, filtre adulte
  engine/UsageTracker.kt     temps d'écran (UsageStatsManager)
  engine/Session.kt          session manuelle / stricte + préférences
  engine/WifiHelper.kt       nom du Wi-Fi actuel
  service/                   service d'accessibilité, écran de blocage, service au premier plan,
                             administrateur d'appareil, redémarrage
  ui/                        écrans (Accueil, Bloquer, Plannings, Stats, Réglages, choix des applis,
                             sites et mots-clés, limites)
  util/                      intents de réglages Android, vérification des permissions, noms d'applis
app/src/test/                tests unitaires (domaines, mots-clés, plannings)
keystore/                    clé de signature Stoppa
```
