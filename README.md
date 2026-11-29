# Bubble Society

Simulation d'une mini société de boules qui ont chacune leurs besoins. Le joueur organise le monde
(murs, zones, défenseurs) pour les faire vivre selon la politique qu'il choisit.

## Lancer le jeu

```sh
./gradlew run                                   # ouvre la fenêtre directement
./gradlew run --args="--help"                   # liste des options
./gradlew console                               # avec la console de debug dans le terminal
./gradlew run --args="--log zone=debug,economy=trace --no-music"
```

Avec Gradle, les options du jeu passent par `--args`. `./gradlew run --console` ne marche pas,
car Gradle prend `--console` pour sa propre option d'affichage : utiliser `./gradlew console` ou
`./gradlew run --args="--console"`.

Ou, sans passer par Gradle à chaque fois :

```sh
./gradlew installDist
app/build/install/app/bin/app --console -v
```

Options principales :

| Option | Effet |
| --- | --- |
| `-c`, `--console` | console de debug en plus de la fenêtre (`help` y liste les commandes) |
| `--no-window` | console seule ; `run` lance une partie |
| `-v` / `-vv` / `-q` | tous les logs en debug / en trace / seulement les erreurs |
| `--log-level <niveau>` | niveau de tous les canaux |
| `--log <canal=niveau,...>` | niveau d'un ou plusieurs canaux |
| `--log-file <fichier>` | copie les logs dans un fichier (avec date et thread) |
| `--no-music`, `--volume <0..1>` | musique coupée, volume |
| `--perf` | mesure du temps passé par image |

## Logs

Les logs passent par SLF4J et Logback. Chaque partie du jeu écrit dans son canal :

| Canal | Contenu |
| --- | --- |
| `app` | lancement, options, machine, console |
| `simulation` | apparitions, morts, conversions, bilan toutes les 10 s, fin de partie |
| `behavior` | décisions des boules : changements d'état, cibles, coups (trace) |
| `zone` | zones fermées ou ouvertes, changements de type |
| `economy` | achats, ventes, zones non payées, bilan de chaque période (trace) |
| `render` | OpenGL, textures, shaders, zoom, taille de la fenêtre |
| `input` | souris, clavier, caméra |
| `ui` | outil choisi, messages affichés au joueur |
| `audio` | périphérique OpenAL, coupures de la musique |
| `perf` | images par seconde |

Niveaux, du plus grave au plus bavard : `error`, `warn`, `info` (par défaut), `debug`, `trace`
(`off` coupe un canal). Pendant la partie, la commande `log` de la console affiche les niveaux et
`log zone trace` en change un ; `log all info` remet tout au même niveau.

Dans le code : `private static final Logger LOG = LoggerFactory.getLogger("society.zone");` puis
`LOG.debug("Zone {} fermée", id);`. Les `{}` évitent de construire le message quand le niveau
est coupé ; pour un message coûteux appelé à chaque pas, tester `LOG.isTraceEnabled()` avant.
