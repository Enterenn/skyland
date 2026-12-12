# Skyland — spécification de reprise (v2)

> Document de passation pour l'agent qui implémente. À lire en entier avant de toucher au code.
> v2 : intègre la revue technique (spawn, minerais, satellites, chevauchement, MapCodec, étages, seed).
> État : décisions verrouillées, prêt à implémenter. Date : 2026-12-12.

---

## 0. TL;DR

Créer **Skyland**, un mod **NeoForge 1.21.1** autonome (id `skyland`, package `net.enterenn.skyland`) qui remplace la génération de l'Overworld par des **îles flottantes sur une grille déterministe seedée**, **une biome vanilla par île**, **3 étages d'altitude**, dans un ciel vide (`minecraft:the_void`), avec des **minerais placés relativement aux îles**.

Inspiré de la branche `origin/generator-builtin` du repo upstream `nuclearobelisk/aeroscapes` (CC0), **sans en être une copie** : on garde le squelette, on jette tout le contenu, on écrit un vrai `ChunkGenerator`.

Pack cible : **SkyCraft** (NeoForge 1.21.1), **Create: Aeronautics** + **Create: Sky** (nuages client-side, aucun conflit de worldgen).

---

## 1. Vision

- Îles flottantes espacées (traversée en aéronef), pas 700 blocs entre chaque.
- Tailles variées, une biome vanilla par île, vide partout ailleurs.
- Ambiance manga *Radiant* : ciels colorés, îles hautes au-dessus des nuages, quelques pics qui traversent la couche de nuages.
- Le mod fonctionne **seul** (sans Create) ; Create est un compagnon, pas une dépendance.

---

## 2. Décisions verrouillées

| Sujet | Décision |
|---|---|
| Loader | NeoForge **21.1.268** (1.21.1), **ModDevGradle** |
| Java | 21 |
| Nom / id / package | **Skyland** / `skyland` / `net.enterenn.skyland` |
| Base | `origin/generator-builtin`, **strippée** de tout le contenu |
| Blocs/items/biomes custom | **aucun** (vanilla uniquement, `the_void` pour le vide) |
| Layout | cellules **512**, jitter **48**, rayon **90–160** |
| Grille | **origine = centre d'une cellule** (cellule 0 = blocs -256..255), île d'origine sans jitter |
| Étages | low 80 %, high 15 %, piercing 5 % |
| Bande de nuages | 160–200 (alignée sur Create: Sky) |
| Seed | **oui, layout seedé par monde** (via `createState`) |
| Structures / caves | **désactivées en v1** (`createStructures`/`applyCarvers` no-op) |
| Minerais | **placement relatif aux îles** (mod) + exemple pack pour Create zinc |
| Spawn | île de la cellule (0,0), rayon 150, low, biome `plains` |

---

## 3. Base de départ / git

- Checkout actuel sur **`main`** (companion Fabric), `AGENTS.md` non suivi. **Ne pas travailler sur `main`.**
- `origin` = `https://github.com/nuclearobelisk/aeroscapes.git` (upstream, pas de force-push, pas de réécriture d'historique).
- Base : **`origin/generator-builtin`** (déjà fetchée) : surcharge de dimension Overworld, biomes void, overhangs, minerais, modificateurs Lithostitched, build Fabric.
- La base **n'a pas de `ChunkGenerator`** : terrain = `minecraft:noise` + biome source multi-noise → espacement/biomes non contrôlables. On remplace ça.
- Licence upstream **CC0-1.0** → réutilisation libre. Licence du nouveau projet : choix utilisateur (non bloquant).

```powershell
git branch --show-current      # main
git status --short             # AGENTS.md non suivi attendu
git switch -c skyland origin/generator-builtin
```

---

## 4. Projet NeoForge

### 4.1 Setup

1. Générer un projet **NeoForge 1.21.1 + ModDevGradle** via https://neoforged.net/mod-generator/ (nom `Skyland`, id `skyland`, package `net.enterenn.skyland`). **Ne pas inventer la version du plugin.**
2. Reporter build/gradle.properties/wrapper/`pack.mcmeta`/`META-INF/neoforge.mods.toml` dans le repo ; supprimer tout le build Fabric.
3. `gradle.properties` : `minecraft_version=1.21.1`, `neo_version=21.1.268`, `mod_id=skyland`, `mod_name=Skyland`, `mod_group_id=net.enterenn.skyland`, `mod_version=0.1.0`.
4. **Aucune dépendance** (ni Fabric API, ni Lithostitched en v1). Toute dépendance future = validation utilisateur.

### 4.2 À supprimer de la base

- `src/client/**`, `aeroscapes.accesswidener`, `aeroscapes.mixins.json`, `src/client/resources/*`
- `src/main/java/.../{block,item,mixin,registry/Aeroscapes*,world/level/levelgen/{pillar,VoidCarver,cluster,util}}`
- tous les `assets/**` et `data/aeroscapes/**` (blocs, items, sons, recettes, loot, jukebox, biomes void, overhangs, ores, modifiers, tags liés)
- tous les `data/minecraft/**` de la base (surface rules, structures, ores...) : on réécrit seulement la dimension

Conserver : `LICENSE`, `.gitignore`, `.gitattributes`, `gradlew`, `gradle/wrapper`, CI (à adapter, §11).

### 4.3 API 1.21.1 vérifiée (mappings officiels)

**Les codecs sont des `MapCodec`, pas des `Codec`** — sinon ça ne compile pas :

```java
public static final DeferredRegister<MapCodec<? extends ChunkGenerator>> CHUNK_GENERATORS =
    DeferredRegister.create(Registries.CHUNK_GENERATOR, MOD_ID);
public static final DeferredRegister<MapCodec<? extends BiomeSource>> BIOME_SOURCES =
    DeferredRegister.create(Registries.BIOME_SOURCE, MOD_ID);
```

`ChunkGenerator` (Mojmap 1.21.1) — méthodes à implémenter/surcharger :

```java
protected abstract MapCodec<? extends ChunkGenerator> codec();
public abstract void buildSurface(WorldGenRegion, StructureManager, RandomState, ChunkAccess);
public abstract void applyCarvers(WorldGenRegion, long, RandomState, BiomeManager,
                                  StructureManager, ChunkAccess, GenerationStep.Carving);
public abstract CompletableFuture<ChunkAccess> fillFromNoise(Blender, RandomState,
                                  StructureManager, ChunkAccess);
public abstract int getBaseHeight(int, int, Heightmap.Types, LevelHeightAccessor, RandomState);
public abstract NoiseColumn getBaseColumn(int, int, LevelHeightAccessor, RandomState);
public abstract void addDebugScreenInfo(List<String>, RandomState, BlockPos);
public abstract int getSeaLevel();  // + getMinY(), getGenDepth(), spawnOriginalMobs(WorldGenRegion)
public int getSpawnHeight(LevelHeightAccessor);                      // override
public ChunkGeneratorStructureState createState(HolderLookup<StructureSet>, RandomState, long); // seed
public void createStructures(RegistryAccess, ChunkGeneratorStructureState, StructureManager,
                             ChunkAccess, StructureTemplateManager); // override no-op
```

`BiomeSource` :

```java
protected abstract MapCodec<? extends BiomeSource> codec();
public abstract Holder<Biome> getNoiseBiome(int, int, int, Climate.Sampler);
protected abstract Stream<Holder<Biome>> collectPossibleBiomes();     // + possibleBiomes()
```

Vérifier la signature du constructeur `NoiseColumn` dans le jar (utilisé par `getBaseColumn`).

---

## 5. Générateur

### 5.1 Classes

| Fichier | Rôle |
|---|---|
| `Skyland.java` | `@Mod`, DeferredRegister (`CHUNK_GENERATOR`, `BIOME_SOURCE`, `PLACEMENT_MODIFIER_TYPE`), init |
| `worldgen/SkylandWorldgen.java` | enregistre `sky_islands`, `island_biomes`, `island_depth` |
| `worldgen/SkyIslandChunkGenerator.java` | `ChunkGenerator` + capture de seed |
| `worldgen/IslandLayout.java` | cellule → île : centre, rayon, étage, épaisseur, biome, îlots (seedé) |
| `worldgen/IslandShape.java` | top/bottom par colonne, warp, effilement, surplombs |
| `worldgen/IslandBiomeSource.java` | biome de l'île ou `the_void` |
| `worldgen/SurfacePalette.java` | biome → top/filler/profondeur + fallback |
| `worldgen/IslandDepthPlacement.java` | `PlacementModifier` : y aléatoire **dans le corps de l'île** (minerais) |

`IslandLayout`/`IslandShape`/`IslandBiomeSource` partagent la **même** logique (fonctions pures, une seule source de vérité).

### 5.2 Grille et spawn (corrigé)

- **Origine au centre d'une cellule** : `cellX = floorDiv(x + cellSize/2, cellSize)` → cellule 0 = blocs -256..255, centre (0,0). Plus de « spawn à 294 blocs du bord ».
- Cellule (0,0) : **jitter = 0**, rayon fixe **150**, étage `LOW`, biome **`minecraft:plains`**.
- Les autres cellules : centre = centre de cellule + jitter ∈ [-48, +48].
- Spawn : `getSpawnHeight` renvoie le sommet de l'île (0,0) + 1 ; `getBaseHeight` cohérent. Tester un monde neuf : le joueur doit apparaître sur l'île, pas dans le vide.

### 5.3 Layout seedé (corrigé)

Le layout **dépend de la seed du monde** :

- Surcharger `createState(HolderLookup<StructureSet>, RandomState, long seed)` → mémoriser la seed (`volatile long`) et appeler `super`.
- La source de biomes lit la même seed (champ partagé / référence depuis le générateur).
- Appelé au démarrage du niveau, **avant** toute génération de chunks (serveur). En solo, client et serveur partagent l'instance → cohérent. En multi, le client ne connaît pas la seed (sa source de biomes reste à 0) : les biomes réels viennent des **paquets de chunks** (palettes synchronisées), donc l'effet est au pire cosmétique. **Tester** couleurs d'herbe/feuillage et sons d'ambiance en multijoueur.
- Fallback documenté si problème : mode « layout non seedé + `salt` de config » (un flag).
- Le hash doit produire des valeurs **indépendantes** (stream splitmix64 : une valeur par caractéristique), pas le même hash pour rayon et épaisseur.

```
h = splitmix64(cellX, cellZ, seed, salt)
v1 = next(h)  -> rayon
v2 = next(h)  -> épaisseur
v3 = next(h)  -> étage
v4 = next(h)  -> biome (index dans le pool)
v5 = next(h)  -> îlots
```

### 5.4 Non-chevauchement (corrigé)

Invariant à respecter dans le code, pas seulement dans la doc :

```
rayonEffectif = rayon * (1 - warpAmplitude * (0.5 + 0.5*noise))   // warp vers l'intérieur uniquement
rayonEffectif ≤ rayon ≤ maxRadius
maxRadius + cellJitter ≤ cellSize/2 - 8
```

Valeurs par défaut : `cellSize=512`, `cellJitter=48`, `maxRadius=160`, `warpAmplitude=0.25`.
→ écart bord-à-bord **garanti ≥ 96** (512 − 2×48 − 2×160), typique 220–280. Le warp ne peut pas créer de contact.
Si l'utilisateur veut plus serré : baisser `cellJitter` à 32 avant de toucher `cellSize`.

### 5.5 Étagement (corrigé : valeurs par étage + clamp)

| Étage | Poids | Sommet | Épaisseur | Contrainte |
|---|---|---|---|---|
| `LOW` | 80 | 115–150 | 40–70 | sommet ≤ 150 (sous les nuages) |
| `HIGH` | 15 | 255–285 | 30–50 | bas ≥ 205 (au-dessus des nuages) |
| `PIERCING` | 5 | 210–240 | 80–110 | bas ≤ 155 et sommet ≥ 205 (traverse la bande) |

- Le bruit de sommet est **clampé dans la plage de l'étage** (pas de ±8 libre).
- Après calcul, re-clamper `top`/`bottom` pour respecter la colonne « Contrainte » : une île `LOW` ne peut pas dépasser 150, une `HIGH` ne peut pas descendre sous 205.
- Monde -64..320 : marge ≥ 30 au-dessus des `HIGH`.
- La bande de nuages est un paramètre (`cloud_band.min/max`) pour rester aligné sur la config de Create: Sky.

### 5.6 Satellites (corrigé)

Les satellites à 0,55–0,95 × rayon tombaient **dans** l'île principale. Nouvelle règle : **îlots détachés verticalement**, même empreinte horizontale (donc même biome en 2D) :

- 0–3 îlots, rayon 12–35, distance horizontale 0,35–0,8 × rayon principal.
- Décalage vertical `±(épaisseur/2 + 25–60)` (au-dessus ou en dessous), **écart vertical ≥ 12** avec l'île.
- Ne jamais dépasser l'empreinte de l'île principale → aucun impact sur l'écartement.
- Option : désactiver les satellites en v1 si ça complique le profil.

### 5.7 Profil / remplissage

Pour chaque colonne (x,z) :

1. Cellules 3×3 voisines ; pour chaque île : `d = dist / rayonEffectif`.
2. `d < 1` : `top = baseTop + bruit2D*amp` (clampé), `scale = (1-d²)^0.5`, `bottom = top - épaisseur*scale`, plus surplomb près du bord (`borderNoise`).
3. Remplir `[bottom, top]` : roche (`stone` par défaut), `top` = surface du biome, 3–5 blocs de filler, 1–2 blocs bas.
4. Pas de boucle sur toute la hauteur ; bornes clampées à `[minY, maxY]` ; écriture par section.
5. `buildSurface` no-op (surface posée ici), `applyCarvers` no-op, `createStructures` no-op, `spawnOriginalMobs` no-op.
6. Vérifier les **heightmaps** (arbres/herbe) ; si besoin `Heightmap.primeHeightmaps` en fin de `fillFromNoise`.

`getBaseHeight` = `top + 1` (première air) si colonne dans une île, sinon `getMinY()`. `getBaseColumn` = colonne de `NoiseColumn` équivalente. `addDebugScreenInfo` = cellule / étage / rayon / biome (utile).

### 5.8 Biome source

- 2D : biome de l'île pour toute la colonne dans son empreinte, sinon **`minecraft:the_void`**.
- `collectPossibleBiomes()`/`possibleBiomes()` = pool + `the_void`.
- Pool = tag `skyland:island_biomes` (vanilla aujourd'hui, moddés plus tard, sans code).
- Biomes conseillés : `plains`, `forest`, `birch_forest`, `taiga`, `snowy_taiga`, `desert`, `savanna`, `jungle`, `swamp`, `cherry_grove`. Exclure océans/rivières/`the_void`/`mushroom_fields`.

### 5.9 Surface

Mapping configurable dans le JSON du générateur, fallback `grass_block/dirt/3` :

| Biomes | top | filler |
|---|---|---|
| desert, badlands | sand | sandstone |
| snowy_*, frozen_* | snow_block | stone |
| taiga, old_growth_* | podzol | dirt |
| swamp, mangrove_swamp | grass (ou mud) | dirt |
| mushroom | mycelium | dirt |
| défaut | grass_block | dirt |

### 5.10 Performance

- Hash + flottants par cellule, cache par cellule si besoin ; aucune allocation dans `getBaseHeight`/`getNoiseBiome`.
- Remplissage par colonnes, jamais de bruit 3D.
- Objectif : chunk en quelques ms (F3), test Chunky ~200 chunks.

---

## 6. Minerais (nouveau — bloquant pour un pack Create)

Les minerais vanilla sont placés à des **Y absolus** (diamant -64..16, redstone <16, or <32...). Des îles à 115–150 n'auront **aucun** de ces minerais, ni le zinc de Create. Solution, sans dépendance :

1. **`PlacementModifier` maison `skyland:island_depth`** (petit code, ~40 lignes) : reçoit `min_fraction`/`max_fraction` (0–1) et place le y **aléatoirement dans le corps de l'île** à la colonne choisie :
   `y = bottom + (top - bottom) * lerp(minFraction, maxFraction, rand)`.
   Enregistrement : `DeferredRegister<PlacementModifierType<?>>` sur `Registries.PLACEMENT_MODIFIER_TYPE`.
   → n'importe quel `configured_feature` (vanilla **ou moddé**) peut être placé dans les îles, sans être lié à des hauteurs absolues.
2. **Minerais vanilla re-placés** en données : `data/skyland/worldgen/configured_feature/ore_*.json` (copies des configs vanilla) + `placed_feature` avec `count`/`in_square`/`skyland:island_depth`.
3. **Ajout aux biomes via biome modifiers NeoForge** (données, pas de dépendance) :
   `data/skyland/neoforge/biome_modifier/add_island_ores.json` → `neoforge:add_features`, biomes `#minecraft:is_overworld`, step `UNDERGROUND_ORES`.
4. **Retirer les placements vanilla absolus** (facultatif mais recommandé, évite des centaines de tentatives inutiles par chunk) : `neoforge:remove_features` sur les features d'ores vanilla, même tag, même step.
5. **Minerais moddés (Create zinc, etc.) : côté pack, pas dans le mod** (éviter une dépendance dure et un crash si le mod est absent). Exemple à fournir dans le doc du pack :

```json
// data/skycraft/worldgen/configured_feature/ore_zinc.json
{ "type": "minecraft:ore", "config": { "size": 9, "discard_chance_on_air_exposure": 0.0,
  "targets": [
    { "target": { "predicate_type": "minecraft:tag_match", "tag": "minecraft:stone_ore_replaceables" },
      "state": { "Name": "create:zinc_ore" } }
  ] } }
```

```json
// data/skycraft/neoforge/biome_modifier/add_zinc.json
{ "type": "neoforge:add_features", "biomes": "#minecraft:is_overworld",
  "features": "skycraft:ore_zinc", "step": "UNDERGROUND_ORES" }
```

(placed feature : `count` + `in_square` + `skyland:island_depth`.)

- Pour des minerais profonds/rares : deux fractions (`0.1–0.4` pour diamant/redstone, `0.4–0.8` pour fer/charbon).
- Si on ajoute plus tard un noyau `deepslate` aux îles épaisses, prévoir les variantes deepslate.

---

## 7. Données / JSON

### 7.1 Dimension (surcharge globale)

`src/main/resources/data/minecraft/dimension/overworld.json` :

```json
{
  "type": "minecraft:overworld",
  "generator": {
    "type": "skyland:sky_islands",
    "biome_source": {
      "type": "skyland:island_biomes",
      "island_biomes": "#skyland:island_biomes",
      "void_biome": "minecraft:the_void",
      "salt": 0
    },
    "cell_size": 512,
    "cell_jitter": 48,
    "radius": { "min": 90, "max": 160 },
    "warp_amplitude": 0.25,
    "cloud_band": { "min": 160, "max": 200 },
    "tiers": {
      "low":      { "weight": 80, "top": { "min": 115, "max": 150 }, "thickness": { "min": 40, "max": 70 } },
      "high":     { "weight": 15, "top": { "min": 255, "max": 285 }, "thickness": { "min": 30, "max": 50 } },
      "piercing": { "weight": 5,  "top": { "min": 210, "max": 240 }, "thickness": { "min": 80, "max": 110 } }
    },
    "noise": { "scale": 0.015, "amplitude": 6.0 },
    "satellites": { "max_count": 3, "radius": { "min": 12, "max": 35 } },
    "origin_island": { "radius": 150, "biome": "minecraft:plains" },
    "surface": {
      "minecraft:desert": { "top": "minecraft:sand", "filler": "minecraft:sandstone", "depth": 4 },
      "minecraft:snowy_taiga": { "top": "minecraft:snow_block", "filler": "minecraft:stone", "depth": 3 },
      "default": { "top": "minecraft:grass_block", "filler": "minecraft:dirt", "depth": 3 }
    }
  }
}
```

Notes :
- `biome_source` lu par le **codec du générateur** (`BiomeSource.CODEC` / `MapCodec`) et passé à `super`.
- `HolderSet<Biome>` via `RegistryCodecs.homogeneousList(Registries.BIOME)` ; `BlockState` via `BlockState.CODEC`.
- Surcharge **globale** de l'Overworld (voulu pour le pack) : documenter comment la désactiver.
- Aucun `dimension_type` custom : on garde `minecraft:overworld` (météo, nuages Create: Sky, sky/fog par biome).

### 7.2 Tag biomes

`data/skyland/tags/worldgen/biome/island_biomes.json` :

```json
{ "values": [
  "minecraft:plains", "minecraft:forest", "minecraft:birch_forest",
  "minecraft:taiga", "minecraft:snowy_taiga", "minecraft:desert",
  "minecraft:savanna", "minecraft:jungle", "minecraft:swamp",
  "minecraft:cherry_grove"
] }
```

### 7.3 Divers

- `META-INF/neoforge.mods.toml` : `modLoader="javafml"`, `loaderVersion="[4,)"`, `[[mods]]`, `[[dependencies.skyland]]` → `neoforge` requis `[21.1,)`, `minecraft` `[1.21.1,1.22)` (format exact du MDK).
- `pack.mcmeta` : celui du MDK 1.21.1, ne pas inventer le `pack_format`.
- `assets/skyland/lang/en_us.json` + `fr_fr.json` (nom du mod). Pas de textures en v1.

---

## 8. Milestones

### M1 — Projet NeoForge qui compile
MDG 1.21.1, package `net.enterenn.skyland`, contenu Aeroscapes supprimé, `mods.toml`.
**Critère** : `.\gradlew.bat compileJava` OK, jar produit, aucun mixin.

### M2 — Générateur + dimension
Classes du §5.1, codecs `MapCodec` enregistrés, dimension + tag biomes, **layout seedé** via `createState`.
**Critère** : monde neuf → îles, vide, spawn sur l'île (0,0) ; deux seeds différentes → îles différentes.

### M3 — Réglages
Grille 512/jitter 48/rayon 90–160, warp clampé (écart min ≥ 96), 3 étages clampés, îlots verticaux.
**Critère** : vol spectateur, écart typique 220–280, aucune île `LOW` > 150, aucune `HIGH` < 205.

### M4 — Biomes/surface
Une biome par île, surface cohérente, arbres/herbe corrects.
**Critère** : `/locate biome minecraft:desert` cohérent, pas d'arbre flottant.

### M5 — Minerais
`island_depth` + ores vanilla en données + biome modifiers ; doc/exemple pour Create zinc (pack).
**Critère** : diamant/redstone/or/fer/charbon présents dans les îles basses ; zinc du pack présent.

### M6 — Intégration pack
Create: Sky (bande de nuages), Create: Aeronautics, DH optionnel, Chunky.
**Critère** : nuages non traversés hors `PIERCING`, pas de crash, génération acceptable.

Commit par milestone (`feat(worldgen): …`, en français). Commit/push seulement sur demande.

---

## 9. Vérifications

- `.\gradlew.bat compileJava` après chaque changement ; `runClient` **seulement sur demande**.
- Monde neuf, 2 seeds, vol spectateur, `/locate biome`, F3, Chunky.
- Vérifier : spawn sur l'île ; features à la bonne hauteur ; `the_void` partout ailleurs ; aucun structure start ; minerais présents ; pas d'erreur de codec/registry dans les logs ; couleurs d'herbe correctes en multi (seed client).
- Serveur dédié : tester aussi (EULA, `online-mode=false`).

---

## 10. Compat / pièges

- **Create: Sky** : nuages 3D **client-side**, aucun bloc → pas de conflit. Bande 160–200 configurable ; `HIGH` ≥ 205, pics `PIERCING` traversent (clipping assumé).
- **Create: Aeronautics** : pas de limite d'altitude ; ne pas mettre de ressource critique sur les îles hautes en v1.
- **Distant Horizons** : rien à faire (génération simple).
- **No Void Structures** : inutile avec `createStructures` no-op.
- Ne pas utiliser la seed dans `getNoiseBiome` **sans** l'avoir injectée via `createState` (sinon incohérence terrain/biomes).
- Ne pas oublier `getBaseColumn` et `addDebugScreenInfo` (abstraits) ni le type `MapCodec` des registres.
- Heightmaps : tester avant de conclure (herbe/arbres).
- Surcharge globale de `minecraft:overworld` : documenter.
- `getSeaLevel()` = -64 (pas de mer) + `getSpawnHeight` override : tester le spawn.
- Ne pas toucher `main`, l'historique upstream, `build/`, `.gradle/`, `run/`, `gradle/wrapper/`.
- Pas de blocs/items/biomes custom, pas de dépendance, pas de structure/cave en v1 sans validation.

Hors périmètre v1 (prévu plus tard) : cascades, ruines, pics décoratifs, structures sur îles, noyau deepslate, biomes moddés (tag déjà prêt), biomes custom « île spéciale ».

---

## 11. AGENTS.md / CI à mettre à jour

- `AGENTS.md` décrit un mod **Fabric** (Loom, Yarn, Lithostitched, split client, access widener) → **le réécrire** pour NeoForge 1.21.1 (MDG, Mojmap, `MapCodec`, Java 21, commandes, structure `worldgen/`, pas de mixins/AT, section minerais/pack).
- `.github/workflows/build.yml` : CI Fabric (JDK 25) → adapter (JDK 21) ou remplacer, **avec validation utilisateur**.
- `README.md` (vide) : description, prérequis, comment désactiver la surcharge de dimension, doc minerais/pack. La règle « ne pas remplir README » devient caduque.

---

## 12. Commandes / références

```powershell
.\gradlew.bat compileJava
.\gradlew.bat build
.\gradlew.bat runClient        # sur demande uniquement
git status --short
```

- Docs 1.21.1 : https://docs.neoforged.net/docs/1.21.1/gettingstarted/
- Mod generator : https://neoforged.net/mod-generator/
- ModDevGradle : https://github.com/neoforged/ModDevGradle
- Mappings 1.21.1 : https://mappings.dev/1.21.1/
- Base : `origin/generator-builtin` (`git show origin/generator-builtin:src/...`)
- Create: Sky : https://www.curseforge.com/minecraft/mc-mods/create-sky
- Aero Islands : https://modrinth.com/mod/aeroscapes-islands

---

## 13. Questions ouvertes (non bloquantes)

- Licence du projet (base CC0 → MIT/CC0/autre).
- Ajustement final de `cellJitter`/`maxRadius` après test visuel.
- `world_preset` sélectionnable en plus de la surcharge globale ? (v1 : surcharge seule.)
- Confirmer le test client/multi du layout seedé avant de figer le mode.
