# Aide de Let's Bend

Let's Bend écoute ton harmonica par le microphone et montre quelle note
tu joues et avec quelle justesse tu l'atteins. L'app est faite pour
travailler les altérations (bends), les overblows et les overdraws sur
un harmonica diatonique à dix trous.

## Premiers pas

- Autorise l'app à utiliser le microphone quand elle le demande. Sans
  microphone, elle peut montrer l'harmonica, mais pas ce que tu joues.
- Ouvre les **Paramètres** et choisis la **Tonalité** et l'**Accordage**
  de ton harmonica. La tonalité est imprimée sur l'harmonica ; la
  plupart des harmonicas de blues ont l'accordage Richter. Avec la
  mauvaise tonalité, l'app marque les mauvaises notes.
- Reviens à l'harmonica et joue une seule note. Sa case s'allume.

## L'harmonica

- L'écran montre les dix trous côte à côte. Les notes soufflées sont
  au-dessus des numéros, les notes aspirées en dessous. Plus loin
  viennent les notes que tu atteins par altération, et tout en haut et
  tout en bas les overblows et les overdraws.
- Les couleurs distinguent les notes : gris pour les notes soufflées et
  aspirées simples, orange pour les altérations soufflées, bleu pour
  les altérations aspirées et magenta pour les overblows et overdraws.
- Tant qu'une note sonne, un trait parcourt sa case. Au milieu de la
  case, tu es exactement sur la note. Au-dessus du milieu tu es trop
  haut, en dessous trop bas. Le trait passe du vert au rouge à mesure
  que tu t'éloignes.
- Touche une note ou clique dessus pour l'afficher en grand. La grande
  note montre aussi l'écart en **cents** ; 100 cents font un demi-ton.
  Touche-la ou clique encore une fois pour la rendre petite.
- La ligne sous le titre montre l'accordage et la tonalité choisis.

## Favoris

Un favori est un harmonica avec sa tonalité et son accordage,
enregistré sous un nom.

- Ouvre le menu de la ligne du haut et choisis **Gérer les favoris**.
  Tu y enregistres l'harmonica choisi, tu renommes un favori ou tu le
  supprimes.
- Le même menu liste tes favoris. Choisis-en un pour passer tout de
  suite à cet harmonica.

## Entraînement

L'entraînement demande les notes d'une gamme, l'une après l'autre.

- Choisis une **Gamme** : la gamme blues, la gamme majeure, la
  pentatonique majeure, l'arpège de l'accord majeur ou des sauts
  d'octave.
- Choisis la **Précision** en cents. Elle dit à quelle distance tu dois
  être pour qu'une note compte : de 5 à 15 c'est strict, de 20 à 30
  convient à la plupart, de 35 à 45 c'est indulgent et un bon début
  pour les altérations difficiles.
- Appuie sur **Démarrer**. L'app montre la note à jouer et l'écart qui
  t'en sépare. Quand tu la tiens dans la précision, la note suivante
  arrive et la progression avance. **Arrêter** termine l'entraînement.

## Paramètres

- **Tonalité** et **Accordage** décrivent ton harmonica. À côté de
  Richter, il y a Country, Paddy Richter, Melody Maker, Natural Minor
  (mineur naturel), Harmonic Minor (mineur harmonique), Diminished
  (diminué), Augmented (augmenté) et Circular. Les harmonicas graves
  figurent comme tonalités « Low » et « Double Low ».
- Le **Diapason** est la fréquence de la note la. La valeur par défaut
  est 442 Hz, car beaucoup d'harmonicas sont accordés un peu au-dessus
  des 440 Hz habituels. Règle la valeur de ton harmonica, sinon toutes
  les notes paraîtront un peu hautes ou basses.
- **Altérations** choisit si les notes s'écrivent avec des dièses ou
  des bémols.
- L'**Algorithme** est la méthode qui trouve la hauteur. **MPM** est la
  plus rapide et celle par défaut. **YIN** est aussi fiable et montre
  moins souvent une note pendant qu'une autre s'éteint. **HYBRID**
  interroge les deux et ne montre une note que si elles sont d'accord :
  le moins de fausses notes, pour le double de calcul.
- La **Confiance** dit à quel point la méthode doit être sûre avant de
  montrer une note. La valeur par défaut est 0.7. Une valeur plus haute
  montre moins de fausses notes mais en manque davantage, surtout dans
  une pièce bruyante ; une valeur plus basse réagit à plus de choses,
  au bruit aussi.
- **Afficher accord** marque toutes les notes d'un accord ou d'une
  double note que tu joues et nomme la technique. C'est expérimental.
  **Confiance d'accord** et **Moteur d'accords** vont avec.
- **Microphone** (ordinateur) choisit l'appareil qui écoute. **Note**
  et **Volume** montrent ce que l'app entend à l'instant ; cela permet
  de vérifier que le bon microphone est choisi.
- **Garder l'écran allumé** (Android) empêche l'écran de s'éteindre
  pendant que tu joues.
- **Réinitialiser** remet tout aux valeurs par défaut.

## Si l'app ne montre pas ce que tu joues

- Rien ne s'allume : vérifie que le microphone est autorisé et, sur
  l'ordinateur, que le bon est choisi. Joue plus près du microphone.
- Le mauvais trou s'allume : vérifie la tonalité et l'accordage dans
  les paramètres.
- Les notes clignotent ou manquent : essaie une confiance plus basse,
  joue des notes seules et nettes, et éloigne-toi des autres sources
  sonores.
- Des notes apparaissent alors que personne ne joue : essaie une
  confiance plus haute ou l'algorithme HYBRID.
- Toutes les notes paraissent un peu hautes ou basses : règle le
  diapason de ton harmonica.

## À propos

L'écran À propos montre la version, ouvre cette aide et les licences
des logiciels dont l'app est faite, et mène au site du projet. L'app
pour ordinateur peut aussi chercher une version plus récente.

## Tes données

Le son du microphone est analysé sur ton appareil pendant que tu joues.
Il n'est ni enregistré, ni conservé, ni envoyé où que ce soit.
