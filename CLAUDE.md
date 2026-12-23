# Règles pour les conversations de développement

La consigne est en général « Traite le ticket n° N ». Pour cela :

1. **Lire d'abord** `CONTRIBUTING.md` et le ticket (besoin, critère d'acceptation, façon de vérifier).
2. **Ne faire que ce que le ticket demande.** Si quelque chose manque, est ambigu ou dépasse le ticket, s'arrêter et le dire avant d'aller plus loin.
3. **Une pull request par ticket**, qui le ferme (`Closes #N`, le mot-clé reste en anglais pour que GitHub ferme le ticket), avec le modèle de PR : ce qui a été testé, ce qui n'a pas été vérifié.
4. **Numéro de version** : la fabrication commune du kit le donne seule (`0.10.N`, N = numéro de fabrication). Seul le `0.10` se change à la main, dans `app/build.gradle.kts`, quand le propriétaire le décide.
5. **Journal `CHANGELOG.md`** : si la PR change quelque chose de visible pour l'utilisateur, ajouter une ligne à la partie en cours (la première, `## 0.10 — …`), sous `### Français` **et** sous `### English`. Voir « Le journal des versions » dans `CONTRIBUTING.md`.
6. **Surveiller la vérification de la PR** (« Fabrication », travail « Essais et APK d'essai ») jusqu'au vert ; corriger si elle échoue.

## Questions et réponses dans le ticket

Les questions se posent et se tranchent dans le ticket lui-même, pour que la décision reste écrite au même endroit que le besoin.

- **Avant de modifier quoi que ce soit**, si le ticket laisse une question ouverte, la poser en **commentaire du ticket** : ce qui est déjà couvert, ce qui manque, la proposition, puis des questions numérotées, chacune avec ses choix possibles et le choix recommandé. Ne rien modifier en attendant.
- Les réponses sont données en commentaire du ticket, sous le titre « Réponses du pilotage ».
- Tu n'es pas prévenu d'un nouveau commentaire : relis le ticket et ses commentaires quand on te dit que les réponses y sont, et avant d'ouvrir la pull request.
- Une réponse qui change le besoin est reportée dans la description du ticket.

## À respecter

- **Aucun vrai billet dans le dépôt** : ni PDF, ni capture, ni vrai nom, référence ou code. Données fictives dans les tests.
- **En français** : messages de commit, tickets et pull requests.
- **Les textes de l'appli tutoient l'utilisateur.**

## Compiler et tester

Il n'y a pas de SDK Android dans l'environnement de travail : les écrans (Compose) ne se compilent que par la vérification de la PR.

Ce qui ne dépend pas d'Android se teste sur place avec le petit projet `outils/tests-jvm/` (JDK 17 ou 21) :

```bash
cd outils/tests-jvm && gradle -q test
```

Il compile `app/src/main/java` sans les fichiers qui dépendent d'Android ou de Compose (liste `kotlin.exclude` dans `outils/tests-jvm/build.gradle.kts`), avec quelques classes Android factices (`outils/tests-jvm/stubs/`), puis lance `app/src/test/java`. **Quand un nouveau fichier dépend d'Android, l'ajouter aux exclusions** (ou compléter les classes factices). Ce dossier ne fait pas partie de la compilation de l'appli.
