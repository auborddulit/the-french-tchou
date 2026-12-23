# Contribuer à The French Tchou

Merci de ton intérêt ! Ce document dit dans quel esprit l'appli est faite, et comment on y travaille.

## L'esprit

1. **Le billet d'abord.** Tchou sert à présenter un code au contrôle, hors ligne, sans échec. Les horaires et le temps réel sont un plus : ils ne doivent jamais gêner l'affichage du billet.
2. **Rien ne sort du téléphone.** Pas de compte, pas de service Google, pas de mesure d'audience. Toute nouvelle connexion réseau se justifie dans son ticket et s'écrit dans l'écran « À propos » et dans le README.
3. **Petite et lisible.** Peu de dépendances, pas d'architecture lourde. Tchou n'achète pas, n'échange pas et ne gère pas de compte : ce n'est pas un remplaçant de SNCF Connect.
4. **Honnête sur ses limites.** Une position est « estimée », des horaires sont « indicatifs », et l'appli n'est pas officielle.
5. **En français, simplement.** Textes courts, tutoiement, pas de jargon.

## La direction

- **Fiable pour les proches** : chaque modification est compilée et testée, l'import est testé sur un jeu de billets, aucun billet courant n'échoue.
- **Solide** : les chantiers techniques de fond, un par un.
- **Ouverte à tous (1.0)** : F-Droid, accessibilité.

Les nouvelles fonctions passent après la fiabilité.

## Comment on travaille

- **Toute modification passe par un ticket.** Un ticket par modification. Il dit le besoin, le critère d'acceptation et la façon de vérifier.
- **Une pull request par ticket**, qui le ferme (`Closes #12`). Le mot-clé reste en anglais : GitHub ne ferme le ticket qu'avec `Closes`, `Fixes` ou `Resolves`. Elle est compilée et testée automatiquement ; elle dit ce qui a été vérifié et ce qui ne l'a pas été.
- **Le numéro de version augmente tout seul** à chaque fusion (`0.10.N`, donné par la fabrication commune du kit) ; on ne le change plus à la main.
- **Le journal `CHANGELOG.md` est complété** par toute pull request qui change quelque chose de visible pour l'utilisateur (voir plus bas).
- **Des tests** pour ce qui peut se tester sans téléphone : lecture des billets, calculs d'horaires, formats de données.

### Le journal des versions (`CHANGELOG.md`)

`CHANGELOG.md`, à la racine du dépôt, sert trois fois : c'est le journal du dépôt, l'écran « Quoi de neuf » de l'appli (le fichier est copié dans l'APK à la fabrication, rien à recopier à la main) et, pour sa première partie, les notes de chaque version publiée.

- **Quand le compléter** : dans toute pull request qui change quelque chose que l'utilisateur voit ou remarque (un écran, un texte, un comportement, un billet mieux lu). Pas pour un changement interne (tests, rangement du code, documents).
- **Comment** : une ligne `- …` ajoutée à la fin de la liste de la partie en cours (la première, par exemple `## 0.10 — décembre 2026`), sous `### Français` **et** sous `### English`, la même idée dans les deux langues. Une phrase courte, pour l'utilisateur, sans jargon ; en français, on le tutoie.
- **Une partie par version X.Y** (0.10, 0.11…). Le troisième chiffre n'y figure pas : il n'est connu qu'après la fusion. Une nouvelle partie, placée en premier, ne commence que lorsque le propriétaire change `0.10` en `0.11` dans `app/build.gradle.kts`.
- **La forme compte** : titre `## version — mois année` (le mois en français, l'appli le traduit en anglais), puis `### Français` et `### English`, puis des lignes de liste. L'écran n'affiche que ces listes. La partie « Versions précédentes » reste la dernière.

### Questions et réponses dans le ticket

Quand la conversation qui traite un ticket a des questions, elles sont posées et tranchées dans le ticket lui-même, pour que la décision reste écrite au même endroit que le besoin.

- Avant de modifier quoi que ce soit, si le ticket laisse une question ouverte, la conversation la pose en commentaire du ticket : ce qui est déjà couvert, ce qui manque, la proposition, puis des questions numérotées, chacune avec ses choix possibles et le choix recommandé. Elle ne modifie rien en attendant.
- Les réponses sont données en commentaire du ticket, sous le titre « Réponses du pilotage ».
- La conversation n'est pas prévenue d'un nouveau commentaire : elle relit le ticket et ses commentaires quand on lui dit que les réponses y sont, et avant d'ouvrir la pull request.
- Une réponse qui change le besoin est reportée dans la description du ticket.

## Jamais de vrai billet dans le dépôt

Le dépôt est public. Un billet contient un nom, une référence de dossier et un code qui donne accès au voyage.

- Ne joins **jamais** un vrai PDF ni une capture d'écran d'un vrai billet à un ticket ou à une pull request.
- Pour signaler un billet mal lu, décris le type de billet (OUIGO, TGV INOUI, TER, Intercités…), où il a été acheté, et ce qui est mal lu.
- Dans les tests, les noms, références et codes sont remplacés par des données fictives.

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

Compilée hors du dépôt officiel, l'appli est une appli d'essai qui s'installe à côté de la vraie (voir « Signature des APK »).

## Signature des APK

Si les secrets du dépôt contiennent une clé, les APK sont signés avec elle :

| Secret | Contenu |
|---|---|
| `TCHOU_KEYSTORE_BASE64` | le fichier `.jks` encodé en base64 |
| `TCHOU_KEYSTORE_PASSWORD` | le mot de passe du keystore |
| `TCHOU_KEY_ALIAS` | l'alias de la clé (keystore PKCS12 : même mot de passe que le keystore) |

Sans ces secrets, la compilation du dépôt officiel s'arrête : aucun APK n'est publié sans la clé privée.

Compilée ailleurs (sur ton ordinateur, dans une copie du dépôt), l'appli est signée avec une **clé de développement publique** (`keystore/dev.keystore`) et devient une appli d'essai à part, `io.github.auborddulit.tchou.dev`, qui s'installe à côté de la vraie sans pouvoir la remplacer.

## Licence

En contribuant, tu acceptes que ta contribution soit publiée sous la licence du projet, GPL-3.0 ou ultérieure.
