# Fiche Google Play (français)

## Textes

- **Titre** (30 max) : `T'as pensé à ? Rappels`
- **Catégorie** : Outils
- **Description courte** (80 max) : `Des rappels pour ne rien oublier, avec le suivi de ce qu'il vous reste.`
- **Description complète** (4000 max) :

```
Changer le filtre de la cafetière, nourrir le chat, changer ses lentilles, prendre un comprimé… « T'as pensé à ? » est là pour vous le rappeler.

Le rappel vous demande si c'est fait : vous répondez « Fait », « Reporter » ou « Ignorer » depuis la notification ou depuis l'écran « Aujourd'hui ». Tant que vous n'avez pas répondu, le rappel reste affiché. Une chose faite en dehors du planning peut être ajoutée à tout moment.

Si vous le souhaitez, l'application compte aussi ce qu'il vous reste, à l'unité (croquettes, piles, comprimés…) ou par contenant entier (tubes, flacons, pots…), et vous prévient avant la panne sèche. Un calendrier permet de retrouver ce qui a été fait, reporté ou oublié, jour après jour.

Pour ajouter un rappel, vous pouvez le saisir ou prendre une photo de l'objet, de sa boîte ou de son code-barres : l'application essaie de l'identifier et de remplir automatiquement les informations connues. Pour une quinzaine d'objets courants (cafetière, carafe filtrante, voiture, lentilles, animaux…), elle propose aussi une liste de rappels d'entretien à cocher, que vous modifiez à votre guise.

L'application est gratuite, sans publicité et sans compte. Elle n'a pas accès à internet : vos données restent sur votre téléphone, et vous pouvez les sauvegarder dans un fichier chiffré que vous choisissez. C'est un logiciel libre (GPL v3 ou ultérieure), qui utilise aussi des composants sous d'autres licences libres.

L'application embarque plusieurs moteurs de reconnaissance pour vous proposer des choix de rappels : reconnaissance d'images, lecture de textes, décodage de codes-barres et de QR-codes. Les photos ne sont pas conservées.

À partir du nom ou du code-barres, les boîtes de médicament sont reconnues grâce à la Base de données publique des médicaments (ANSM, HAS, Assurance Maladie), incluse dans l'application, sous Licence Ouverte.

Ce n'est pas un dispositif médical et elle ne donne aucun conseil de santé : pour cela, voyez un médecin ou un pharmacien. Un rappel peut aussi arriver en retard ou ne pas arriver (téléphone éteint, économie d'énergie) : ne comptez pas sur lui seul si un oubli peut être grave.
```

## Informations

- Gratuite, sans achat intégré, sans publicité
- Contact : `gilles.apps@grandou.net`
- Politique de confidentialité : <https://ggrandou.github.io/rappels/confidentialite>
- Sécurité des données : aucune donnée collectée ni partagée
- Public cible : 18 ans et plus

## Visuels

- `visuels/captures/` : 8 captures 1080 × 2160 (Play n'en accepte pas plus), à envoyer dans cet ordre (refaites le 2026-12-20 avec la 0.9.9) :
  1. `1-aujourdhui` : « Aujourd'hui », cartes faite et en retard, alerte de stock bas
  2. `2-historique` : calendrier en anneaux
  3. `3-rappels` : liste des rappels, stock bas en ambre
  4. `4-detail` : fiche d'un rappel, stock et rythmes
  5. `5-ajout` : nouveau rappel, caméra en premier
  6. `6-propose` : rappels proposés pour un objet
  7. `7-notif` : notifications avec « Fait / Reporter / Ignorer »
  8. `8-camera` : écran caméra, datamatrix encadré
- Les données sont inventées (`visuels/demo_data.py`), copiées dans la base de l'app sur le S8 de test ; écran forcé en 1080 × 2160 par `wm size` (Play refuse plus de 2:1), barre d'état propre par le mode démo de SystemUI (19:50, et 23:50 pour la notification), puis `wm size 1080x2220` pour remettre l'écran.
- **La 8 est un montage** : l'aperçu de la caméra est une photo factice collée sur la vraie capture de l'écran, et le cadre « Code » est dessiné comme le fait `ui/Detections.kt` (trait ambre de 3 dp sur un trait noir, étiquette blanche sur fond noir). Les autres sont de vraies captures.
- `visuels/icone-512.png` et `visuels/bandeau-1024x500.png`, générés depuis les SVG voisins : `rsvg-convert icone.svg -o icone-512.png` (de même pour le bandeau, puis retirer le canal alpha).

## Notes de version (500 max)

### 0.9.10

```
- « Archiver » devient « Supprimer » : au choix, en gardant l'historique ou définitivement, avec confirmation.
- Les rappels supprimés se retrouvent dans « Plus » ; un rappel récupéré revient sans rythme.
- Les prises d'un rythme supprimé restent dans l'historique.
- La caméra devient facultative : sans caméra arrière, la saisie est manuelle.
- Accès à la caméra refusé : un message mène aux réglages.
```

### 0.9.9

```
- Un rythme commence demain quand toutes ses heures du jour sont passées (plus de rappel « en retard » immédiat).
- Le stock de départ est demandé ; les rappels proposés sont créés avec le rappel ; un rythme est proposé après la création.
- Recherche dans les icônes, date sur « Aujourd'hui », rythmes décrits en phrases.
- Message « Annuler » après un archivage ou un ajout ponctuel.
- Nombreuses retouches de textes et d'affichage.
```

### 0.9.8

```
- Ajout d'un rappel en deux étapes (nom et contenant, puis stock). Suivi du stock et alerte de stock bas deviennent deux réglages séparés.
- Une boîte reconnue dans la base de médicaments est résumée en une phrase.
- Ajout ponctuel : écran dédié en deux étapes.
- Rythme « Tous les » : date du premier rappel au choix, boutons - / +.
```

### 0.9.7

```
- Nouveau : choix de la façon de compter le stock. Au nombre d'unités (comprimés…), avec les boîtes déduites, ou au nombre de contenants (tubes, flacons, pots…), avec un bouton « terminé » sur la carte du jour.
- La base de médicaments propose de compter par contenant les crèmes, sirops et sprays.
- Les notifications affichent le dessin du rappel et ne répètent plus l'heure.
- L'alerte de stock bas disparaît quand le stock est reconstitué.
```

### 0.9.6

```
- Correction : le bouton « Ajouter » reste affiché dans « Rappels » quand tous les rappels sont archivés.
```

### 0.9.5

```
- Ajout d'un rappel : l'appareil photo passe en premier, avec un grand bouton « Ajouter automatiquement avec la caméra ». La saisie manuelle (nom et dessin) vient juste dessous.
- Sur l'écran photo, chaque dessin proposé porte son nom.
```

### 0.9.4

```
- La durée du report est réglable (« Plus »), et le bouton « Reporter » de la notification est plus court.
- Présentation de démarrage revue : elle explique l'ajout d'un rappel avec la photo ou le code-barres. Elle s'affiche une fois de plus.
- Description de l'application simplifiée.
```

### 0.9.2

```
Application optimisée et composants mis à jour. Aucun changement de fonctionnement.
```

### 0.9.1

```
Application optimisée et composants mis à jour. Aucun changement de fonctionnement.
```

### 0.9.0

```
Première version : des rappels qui demandent si c'est fait, le suivi du stock, un historique en calendrier, l'ajout par photo et la sauvegarde chiffrée.
```
