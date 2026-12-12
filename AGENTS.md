# Skyland: project rules (supplements the global AGENTS.md)

NeoForge mod (mod id `skyland`) for Minecraft 1.21.1. Replaces the Overworld generation with floating islands on a seeded grid. Spec: `SKYLAND-PLAN.md`. Base: `origin/generator-builtin` (upstream `nuclearobelisk/aeroscapes`, CC0), stripped of all content.

## Stack
Java 21, Minecraft 1.21.1, NeoForge `21.1.268`, ModDevGradle `2.0.150` (`net.neoforged.moddev`, Mojang official mappings), Gradle 9.2.1 wrapper. No dependencies, no mixins, no access transformers, no datagen, no tests, no linter/formatter. `pack_format` 48.

## Commands
- Check after a change: `.\gradlew.bat compileJava` (Windows). Full `build` / `runClient` / `runServer`: only on request.
- Needs a JDK 21 on PATH or `JAVA_HOME` set.
- `neoforge.mods.toml` (in `src/main/templates/`) gets its `${...}` values from `gradle.properties`; bump `mod_version` for releases.

## Structure
- `src/main/java/net/enterenn/skyland/`: `Skyland` (`MOD_ID`, `LOGGER`).
- `worldgen/`: `SkylandWorldgen`, `SkyIslandChunkGenerator`, `IslandLayout`, `IslandShape`, `IslandBiomeSource`, `SurfacePalette`, `IslandDepthPlacement`.
- `src/main/resources/assets|data/skyland/`: hand-written JSON (no datagen), 1.21.1 folder names (`worldgen/`, `tags/worldgen/biome/`, `loot_table`, `recipe`).

## Git
- Branch `skyland` (from `origin/generator-builtin`). Never force-push; upstream history read-only. One branch per task.
- Commit messages: `type(scope): summary`, in French. Commit/push only on request.

## NeoForge rules
- Registration via `DeferredRegister` on `Registries.*`, registered in the `Skyland` constructor against the mod event bus. Names via `Identifier.of(Skyland.MOD_ID, name)`.
- Worldgen codecs are `MapCodec`, not `Codec` (registries `CHUNK_GENERATOR`, `BIOME_SOURCE`, `PLACEMENT_MODIFIER_TYPE`).
- Custom `ChunkGenerator`/`BiomeSource`/`PlacementModifier`: register in the vanilla registry and wire from `data/minecraft/dimension/overworld.json` (dimension override).
- Ores: `skyland:island_depth` placement modifier + vanilla ore copies in `data/skyland/worldgen/`, added via NeoForge biome modifiers (`data/skyland/neoforge/biome_modifier/`). Modded ores (Create zinc…) go in the pack, not here.
- New dependency: `build.gradle` + `gradle.properties` + `neoforge.mods.toml` `depends`, and tell me first.

## Do not touch
`build/`, `.gradle/`, `run/`, `runs/`, `gradle/wrapper/` (CI validates the wrapper), `LICENSE`, `.gitattributes`/`.gitignore`.
