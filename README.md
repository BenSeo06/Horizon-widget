# Horizon — Widget météo & horloge pour Android

Widget d'écran d'accueil élégant : heure, date, ville, météo en temps réel, prévisions heure par heure ou jour par jour, et podomètre — en **4×1**, **4×2** et **4×3**.

- Fond « ciel réel » dessiné à la volée (nuit étoilée, soleil, nuages, pluie, neige, orage, brouillard, aube/crépuscule) avec montagnes et sapins
- Ou fond uni sombre / clair / AMOLED / verre / orange / Material You
- Météo **sans clé API** via Open-Meteo (Auto, Météo-France AROME/ARPEGE, ECMWF, DWD ICON, NOAA GFS)
- Podomètre matériel, **sans Google Play Services**
- Écran de réglages avec aperçu en direct et bouton « Appliquer au widget »
- Prévisions heure par heure ou 7 jours en 4×2 et 4×3
- Icônes personnalisables (couleur, monochrome ou émojis au choix)
- **1.1** — Météo détaillée dans l'appli (24 h, 7 jours, UV, qualité de l'air, soleil, lune)
- **1.1** — Résumé intelligent sur le widget (« Pluie vers 15h », « Gel cette nuit »…), ligne d'infos au choix
- **1.1** — Lune dessinée selon sa phase réelle, risque de pluie dans les prévisions, alerte pluie
- **1.1** — Thèmes en un geste, historique des pas sur 7 jours, réglages réorganisés
- Mises à jour automatiques : téléchargement en Wi-Fi depuis les Releases puis notification d’installation

## Télécharger l'APK

Chaque push sur `main` compile l'APK automatiquement (GitHub Actions) et le publie dans **Releases** :
`https://github.com/BenSeo06/horizon-widget/releases/latest`

L'application vérifie elle-même les nouvelles versions (Réglages → Système → « Vérifier les mises à jour »).

## Réglages disponibles

| Section | Options |
|---|---|
| Fond & transparence | Opacité, arrondi, 9 styles de fond, test des conditions météo dans l'aperçu, afficher ville / date / min-max / condition / détails |
| Podomètre | Afficher, taille, icône (émoji au choix ou personnalisé), objectif, remise à zéro |
| Actions au clic | Heure : Horloge auto / appli choisie / réglages / rien — Météo : ouvrir l'appli Météo + actualiser / actualiser / basculer heures-jours / réglages — raccourci discret « ⋯ » |
| Prévisions | Heure par heure, jour par jour ou masqué, 2 à 7 éléments, mise en avant du 1er créneau |
| Couleur du texte | Automatique ou nuancier + code hexadécimal |
| Tailles de police | Date, heure, ville, température, prévisions |
| Formats | Heure auto / 24 h / 12 h, secondes, 6 formats de date |
| Météo | Source, °C / °F, km/h / m/s / mph, fréquence d'actualisation (15 min à 3 h) |
| Localisation | GPS (avec option arrière-plan) ou ville choisie (recherche) |
| Système | Optimisation batterie, infos appli, version, mises à jour GitHub |

## Compiler en local

Prérequis : Android Studio (ou JDK 17 + SDK Android 35).

```
./gradlew assembleRelease
```

L'APK se trouve dans `app/build/outputs/apk/release/`.

## Signature

Par défaut, l'APK est signé avec `app/horizon-public.jks` (clé publique de dépannage, pour que les mises à jour s'installent par-dessus les précédentes).
Pour une clé privée, ajoutez ces secrets au dépôt GitHub (Settings → Secrets and variables → Actions) :

- `KEYSTORE_BASE64` : le fichier `.jks` encodé en base64
- `KEYSTORE_PASSWORD`, `KEY_ALIAS`, `KEY_PASSWORD`

⚠️ Changer de clé oblige à désinstaller une fois l'ancienne version.

## Stack

Kotlin · Jetpack Compose (Material 3) pour les réglages · RemoteViews pour les widgets · WorkManager · Open-Meteo.

---
Développé par Pure Studio — purestudio.fr
