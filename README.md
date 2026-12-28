> [!NOTE]
> **Appli non officielle** : The French Tchou n'est ni éditée ni approuvée par la SNCF.
> **Unofficial app**: The French Tchou is neither published nor endorsed by SNCF.

<img src="docs/icon.png" alt="" width="96" align="right">

# The French Tchou

Tes billets de train SNCF (OUIGO, TGV INOUI, TER, Intercités) dans ta poche, sur ton téléphone Android : le code à présenter au contrôle, les arrêts et le temps réel, **sans Google et sans compte**.

*Plus loin, plus vite, plus tchou…*

## Ce qu'elle fait

Tu importes le PDF reçu par mail, Tchou lit le billet tout seul (trajet, date, horaires, voiture, place, référence) et découpe le code Aztec pour l'afficher en grand au contrôle. Les billets ne quittent jamais le téléphone.

- Import d'un ou plusieurs billets PDF : bouton « Importer » ou « Partager → Tchou » depuis l'appli mail. Chaque billet est vérifié et validé un par un.
- Lecture automatique des infos, toutes modifiables avant l'enregistrement.
- Liste des voyages à venir et passés, avec les correspondances.
- Code du billet en plein écran, luminosité au maximum et écran maintenu allumé.
- Ajout au calendrier : un événement par train, avec le train, la voiture et la place en lieu, les passagers, la référence, la correspondance et un lien vers le billet.
- Thème clair, sombre ou système, et couleur d'accent (dont la couleur du thème Android).
- En français ou en anglais.
- Sauvegarde et restauration de tous les billets dans un fichier ZIP.

Horaires et temps réel :

- Arrêts du train, récupérés une fois puis gardés hors ligne : ton trajet, l'origine et le terminus.
- Retards et suppressions en temps réel, la veille, le jour et le lendemain du voyage.
- Sur l'écran d'accueil, le jour du voyage : « À l'heure », retard au départ et à l'arrivée, ou « Supprimé » sur la carte du train, et mise en avant selon les heures réelles. L'accueil n'actualise le temps réel que le jour d'un voyage (au plus toutes les 2 minutes, tant qu'il est affiché) : à partir de 4 h avec l'API SNCF, 1 h 30 avant le départ avec l'open data, dont le flux ne contient un train qu'à moins d'une heure de son départ ; les autres jours, il ne télécharge rien. Avec l'open data, c'est le même fichier public pour tous ; avec l'API SNCF, le numéro et la date du train sont envoyés.
- Position estimée du train sur le schéma de la ligne (d'après les horaires et les retards : la SNCF ne publie pas de position GPS).
- Tableau des départs et arrivées de chaque gare, et gares favorites sur l'écran d'accueil.
- Actualisation du temps réel automatique (par défaut) ou manuelle : en manuelle, rien n'est téléchargé pour le temps réel sans appui sur « Actualiser », et chaque écran affiche l'heure du dernier temps réel connu. Une alerte (50 Mo par jour par défaut, réglable) prévient une fois par jour quand le temps réel a beaucoup téléchargé sur données mobiles.

Deux sources au choix, dans les Réglages :

- **Open data** (par défaut, sans clé) : les horaires SNCF publiés en open data (TGV, Intercités, TER, environ 6 Mo) sont téléchargés puis gardés sur le téléphone, et mis à jour chaque semaine en Wi-Fi. Les retards viennent du flux temps réel public de la SNCF (environ 1 Mo par actualisation). Les voies ne sont pas disponibles.
- **API SNCF** : avec une clé personnelle de l'[API SNCF](https://numerique.sncf.com/startup/api/token-developpeur/) (gratuite, sur demande). Les voies s'affichent quand la SNCF les publie.

Ces informations sont données à titre indicatif : en gare, l'affichage de la SNCF fait foi.

## Installer

Télécharge `TheFrenchTchou.apk` depuis la [dernière version](../../releases/latest) sur ton téléphone et ouvre-le. Android te demandera d'autoriser l'installation depuis ton navigateur ou ton gestionnaire de fichiers.

Chaque pull request est compilée et testée avant fusion. Une fois fusionnée, la modification compile automatiquement un nouvel APK (voir l'onglet *Actions*), qui remplace la dernière version. Ce qui change d'une version à l'autre est dans [CHANGELOG.md](CHANGELOG.md), et dans l'appli : « À propos », puis « Quoi de neuf ».

Pour compiler l'appli toi-même, comprendre la signature des APK ou contribuer, voir [CONTRIBUTING.md](CONTRIBUTING.md).

## Vie privée

Pas de compte, pas de publicité, pas de mesure d'audience, aucun service Google. Les billets restent dans le stockage privé de l'appli, sur le téléphone.

Ce que l'appli envoie sur Internet :

- En open data, Tchou télécharge des fichiers publics, les mêmes pour tout le monde (les horaires sur le serveur open data de la SNCF, le temps réel sur transport.data.gouv.fr) : rien sur tes trains ni sur toi n'est envoyé.
- Avec l'API SNCF, Tchou envoie le numéro et la date du train, ou l'identifiant d'une gare, jamais le billet ni ton nom.

Et rien d'autre :

- Les boutons « Rejoindre la gare de départ » et « Continuer après l'arrivée » n'apparaissent que si Dirty Hurry (ou Padpermi, son ancien nom) est installé. Un appui lui envoie, sur le téléphone, la gare et l'heure seulement (jamais ton nom, ta référence, ta voiture, ta place ni ton code) ; Tchou n'ajoute aucune connexion réseau.
- Dirty Hurry peut aussi ouvrir un de tes billets dans Tchou (lien `tchou://billet?date=…&de=…&a=…&heure=…`). Tchou cherche le billet sur ton téléphone et ne lui répond rien, pas même « trouvé » ou « pas trouvé » ; aucune connexion réseau.
- « Ajouter au calendrier » remet à ton appli de calendrier, où tu valides l'événement, le nom des passagers, la référence, la voiture et la place. Si ton agenda est synchronisé en ligne, ces informations le suivent ; Tchou n'ajoute aucune connexion réseau.
- Le compteur du volume téléchargé pour le temps réel (données mobiles et Wi-Fi, journée en cours seulement) reste sur le téléphone : il n'est envoyé nulle part, et le réglage d'actualisation n'ajoute aucune connexion.

## Licence

The French Tchou est un logiciel libre, distribué sous la licence GNU GPL version 3 ou ultérieure : tu peux l'utiliser, l'étudier, le modifier et le redistribuer. Il est fourni sans aucune garantie. Voir [LICENSE](LICENSE).

Horaires : SNCF, jeux « Horaires des lignes TGV, Intercités et TER » et temps réel GTFS-RT, via [transport.data.gouv.fr](https://transport.data.gouv.fr), sous licence ODbL.

Police du titre : [Outfit](https://github.com/Outfitio/Outfit-Fonts) (SIL Open Font License 1.1), fournie par le [kit graphisme](https://github.com/auborddulit/kit-graphisme-app) (licence MIT), voir `kit-graphisme-app/licences/Outfit-OFL.txt`.

Bibliothèques utilisées : [PdfBox-Android](https://github.com/TomRoush/PdfBox-Android) et [ZXing](https://github.com/zxing/zxing) (Apache 2.0), AndroidX, Jetpack Compose et Kotlin (Apache 2.0), [Bouncy Castle](https://www.bouncycastle.org) (licence MIT, apportée par PdfBox-Android).

---

## English

The French Tchou is a small, free Android app that keeps your SNCF train tickets (OUIGO, TGV INOUI, TER, Intercités) on your phone: the code to show the inspector, the stops and live updates, **without Google and without an account**.

*Further, faster, tchou-er…*

**What it does.** You import the PDF you received by email. Tchou reads the ticket by itself (journey, date, times, coach, seat, reference) and shows its code full screen for the inspection, offline. It can also show the train's stops, delays and cancellations, an estimated position of the train, and station departure boards, from SNCF open data (default, no key) or from the SNCF API (with your own key). This information is only a guide: at the station, the SNCF displays take precedence. The app is available in French and in English.

**Install.** Download `TheFrenchTchou.apk` from the [latest release](../../releases/latest) on your phone and open it. What changes from one version to the next is in [CHANGELOG.md](CHANGELOG.md). To build the app yourself or to contribute, see [CONTRIBUTING.md](CONTRIBUTING.md) (in French).

**Privacy.** No account, no ads, no analytics, no Google services. Your tickets stay on your phone. If you use “Add to calendar”, the passenger names, booking reference, coach and seat are handed to your calendar app, which may sync them online. The app only connects to the Internet for train times: with open data it downloads public files, the same for everyone (the timetable from SNCF's open data server, live updates from transport.data.gouv.fr); with the SNCF API it sends the number and date of your trains and the stations you view, never your ticket or your name.

**Licence.** Free software, GPL-3.0 or later, see [LICENSE](LICENSE). It comes with no warranty. Timetables: SNCF, ODbL licence.
