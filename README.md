# The French Tchou

Tchou est une petite appli Android libre pour garder ses billets de train SNCF (OUIGO, TGV INOUI, TER, Intercités) sur son téléphone, **sans Google et sans compte**. Les billets ne quittent jamais le téléphone.

On importe le PDF reçu par mail, Tchou lit le billet tout seul (trajet, date, horaires, voiture, place, référence) et découpe le code Aztec pour l'afficher en grand au contrôle.

## Fonctions

- Import d'un ou plusieurs billets PDF : bouton « Importer » ou « Partager → Tchou » depuis l'appli mail. Chaque billet est vérifié et validé un par un.
- Lecture automatique des infos, toutes modifiables avant l'enregistrement.
- Liste des voyages à venir et passés, avec les correspondances.
- Code du billet en plein écran, luminosité au maximum et écran maintenu allumé.
- Ajout au calendrier : un seul événement pour tout le voyage, correspondances comprises.
- Thème clair, sombre ou système, et couleur d'accent (dont la couleur du thème Android).
- Sauvegarde et restauration de tous les billets dans un fichier ZIP.

Horaires et temps réel :

- Arrêts du train, récupérés une fois puis gardés hors ligne : ton trajet, l'origine et le terminus.
- Retards et suppressions en temps réel, la veille, le jour et le lendemain du voyage.
- Sur l'écran d'accueil, le jour du voyage : « À l'heure », retard ou « Supprimé » sur la carte du train, et mise en avant selon les heures réelles. L'accueil n'actualise le temps réel que le jour d'un voyage (au plus toutes les 2 minutes, tant qu'il est affiché) : à partir de 4 h avec l'API SNCF, 1 h 30 avant le départ avec l'open data, dont le flux ne contient un train qu'à moins d'une heure de son départ ; les autres jours, il ne télécharge rien. Avec l'open data, c'est le même fichier public pour tous ; avec l'API SNCF, le numéro et la date du train sont envoyés.
- Position estimée du train sur le schéma de la ligne (d'après les horaires et les retards : la SNCF ne publie pas de position GPS).
- Tableau des départs et arrivées de chaque gare, et gares favorites sur l'écran d'accueil.
- Actualisation du temps réel automatique (par défaut) ou manuelle : en manuelle, rien n'est téléchargé pour le temps réel sans appui sur « Actualiser », et chaque écran affiche l'heure du dernier temps réel connu. Une alerte (50 Mo par jour par défaut, réglable) prévient une fois par jour quand le temps réel a beaucoup téléchargé sur données mobiles.

Deux sources au choix, dans les Réglages :

- **Open data** (par défaut, sans clé) : les horaires SNCF publiés en open data (TGV, Intercités, TER, environ 6 Mo) sont téléchargés puis gardés sur le téléphone, et mis à jour chaque semaine en Wi-Fi. Les retards viennent du flux temps réel public de la SNCF (environ 1 Mo par actualisation). Les voies ne sont pas disponibles.
- **API SNCF** : avec une clé personnelle de l'[API SNCF](https://numerique.sncf.com/startup/api/token-developpeur/) (gratuite, sur demande). Les voies s'affichent quand la SNCF les publie.

## Installer

Télécharge le fichier `.apk` de la [dernière version](../../releases/tag/derniere-version) depuis ton téléphone et ouvre-le. Android te demandera d'autoriser l'installation depuis ton navigateur ou ton gestionnaire de fichiers.

Chaque pull request est compilée et testée avant fusion. Une fois fusionnée, la modification compile automatiquement un nouvel APK (voir l'onglet *Actions*), qui remplace la dernière version.

## Vie privée

Les billets restent dans le stockage privé de l'appli, sur le téléphone.

- En open data, Tchou télécharge des fichiers publics, les mêmes pour tout le monde : rien sur tes trains ni sur toi n'est envoyé.
- Avec l'API SNCF, Tchou envoie le numéro et la date du train, ou l'identifiant d'une gare, jamais le billet ni ton nom.
- Les boutons « Rejoindre la gare de départ » et « Continuer après l'arrivée » n'apparaissent que si Padpermi est installé. Un appui lui envoie, sur le téléphone, la gare et l'heure seulement (jamais ton nom, ta référence, ta voiture, ta place ni ton code) ; Tchou n'ajoute aucune connexion réseau.
- Padpermi peut aussi ouvrir un de tes billets dans Tchou (lien `tchou://billet?date=…&de=…&a=…&heure=…`). Tchou cherche le billet sur ton téléphone et ne répond rien à Padpermi, pas même « trouvé » ou « pas trouvé » ; aucune connexion réseau.
- Le compteur du volume téléchargé pour le temps réel (données mobiles et Wi-Fi, journée en cours seulement) reste sur le téléphone : il n'est envoyé nulle part, et le réglage d'actualisation n'ajoute aucune connexion.

## Signature

Si les secrets du dépôt contiennent une clé, les APK sont signés avec elle :

| Secret | Contenu |
|---|---|
| `TCHOU_KEYSTORE_BASE64` | le fichier `.jks` encodé en base64 |
| `TCHOU_KEYSTORE_PASSWORD` | le mot de passe du keystore |
| `TCHOU_KEY_ALIAS` | l'alias de la clé (keystore PKCS12 : même mot de passe que le keystore) |

Sans ces secrets, la compilation du dépôt officiel s'arrête : aucun APK n'est publié sans la clé privée.

Compilée ailleurs (sur ton ordinateur, dans une copie du dépôt), l'appli est signée avec une **clé de développement publique** (`keystore/dev.keystore`) et devient une appli d'essai à part, `io.github.auborddulit.tchou.dev`, qui s'installe à côté de la vraie sans pouvoir la remplacer.

## Compiler soi-même

Le kit graphisme commun (thème, couleurs, police, composants) est un sous-module Git, dans `kit-graphisme-app/` : il faut le récupérer avec le reste.

```
git clone --recurse-submodules https://github.com/auborddulit/the-french-tchou.git
```

Dans un dépôt déjà cloné :

```
git submodule update --init
```

Puis :

```
./gradlew assembleRelease
```

Il faut un JDK 17 et le SDK Android (API 35).

## Contribuer

L'esprit du projet et les règles de travail sont dans [CONTRIBUTING.md](CONTRIBUTING.md). Toute modification passe par un ticket. Ne joins jamais un vrai billet à un ticket : le dépôt est public.

## Licence

GPL-3.0 ou ultérieure, voir [LICENSE](LICENSE).

Horaires : SNCF, jeux « Horaires des lignes TGV, Intercités et TER » et temps réel GTFS-RT, via [transport.data.gouv.fr](https://transport.data.gouv.fr), sous licence ODbL.

Police du titre : [Outfit](https://github.com/Outfitio/Outfit-Fonts) (SIL Open Font License 1.1), fournie par le [kit graphisme](https://github.com/auborddulit/kit-graphisme-app), voir `kit-graphisme-app/licences/Outfit-OFL.txt`.

Bibliothèques utilisées : [PdfBox-Android](https://github.com/TomRoush/PdfBox-Android) et [ZXing](https://github.com/zxing/zxing) (Apache 2.0), AndroidX et Jetpack Compose (Apache 2.0).
