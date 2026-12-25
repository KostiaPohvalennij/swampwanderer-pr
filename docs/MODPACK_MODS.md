# Склад модпаку (`vst`, Minecraft 1.21.1 NeoForge)

Актуально станом на **2026-12-26** за вмістом `staging/server/mods` та `staging/client/mods`.
- **Сервер (`staging/server/mods`):** `58` модів (`50` спільних + `8` серверних).
- **Клієнт (`staging/client/mods`):** `73` моди (`50` спільних + `23` клієнтських).

---

## Видалені моди
| Мод | Причина |
| :--- | :--- |
| **Epic Fight: Skill Tree** (`epicfight-skilltree`) | Замінено власною системою прогресії та класів у `swampwanderer`. |
| **Pufferfish's Skills** (`puffish_skills`) | Дублював дерево прокачки; прибрано в межах Фази 1 (#30). |

---

## Спільні моди (`50` JAR — і клієнт, і сервер)

### Ядро RPG, боївки, магії та контенту
- `swampwanderer-1.0.0.jar` — основний мод проєкту.
- `epic-fight-21.17.3.1-mc1.21.1-neoforge.jar`, `WeaponsOfMiracles-2.0.178.jar`, `invincible-21.15.8.2-mc1.21.1-neoforge.jar`, `epicfightcompat-1.1.0-mc1.21.1-neoforge.jar`, `efiscompat-3.1.0.jar`.
- `irons_spellbooks-1.21.1-3.16.4.jar`, `irons_lib-1.21.1-2.4.0.jar`, `irons-spells-epicfight-armor-compat-1.7.4-mc1.21.1-neoforge.jar`.
- `geckolib-neoforge-1.21.1-4.9.6.jar`, `player-animation-lib-forge-2.0.4+1.21.1.jar`, `aaa_particles-neoforge-1.21.1-2.2.3.jar`.
- `curios-neoforge-9.6.1+1.21.1.jar`, `artifacts-neoforge-13.2.5.jar`, `relics-1.21.1-0.10.7.8.jar`, `ApothicAttributes-1.21.1-2.11.0.jar`, `ApothicSpawners-1.21.1-1.4.0.jar`.
- `GatewaysToEternity-1.21.1-5.1.0.jar`, `corpse-neoforge-1.21.1-1.1.22.jar`, `lootr-neoforge-1.21.1-1.11.38.127.jar`.
- `easy_npc-neoforge-1.21.1-7.21.0.jar`, `easy_npc_bundle-neoforge-1.21.1-7.21.0.jar`, `easy_npc_config_ui-neoforge-1.21.1-7.21.0.jar`.

### Квести, команди, голос, білдинг і скриптинг
- `ftb-library-neoforge-2101.1.40.jar`, `ftb-teams-neoforge-2101.1.12.jar`, `ftb-chunks-neoforge-2101.1.24.jar`, `ftb-quests-neoforge-2101.1.39.jar`, `FTBQuestsOptimizer-neoforge-3.2.0-1.21.1.jar`.
- `kubejs-neoforge-2101.7.2-build.381.jar`, `rhino-2101.2.7-build.85.jar`, `entityjs-1.5.2.jar`, `worldedit-mod-7.3.8.jar`.
- `voicechat-neoforge-1.21.1-2.6.22.jar` *(UDP `24454`)*.

### UI, бібліотеки та спільна оптимізація
- `jei-1.21.1-neoforge-19.64.0.455.jar`, `Jade-1.21.1-NeoForge-15.10.6.jar`, `better-advanced-tooltips-2101.1.0-build.5.jar`.
- `lithium-neoforge-0.15.4+mc1.21.1.jar`, `modernfix-neoforge-5.28.0+mc1.21.1.jar`, `ferritecore-7.0.3-neoforge.jar`, `FastSuite-1.21.1-6.0.7.jar`, `Clumps-neoforge-1.21.1-19.0.0.1.jar`, `Chunky-NeoForge-1.4.23.jar`, `spark-1.10.124-neoforge.jar`, `packetfixer-3.3.1-1.20.5-1.21.X-merged.jar`.
- `architectury-13.0.12-neoforge.jar`, `ForgeConfigAPIPort-v21.1.6-1.21.1-NeoForge.jar`, `mezz_config-1.21.1-neoforge-0.7.1-standalone.jar`, `OctoLib-NEOFORGE-0.6.3.3+1.21.jar`, `papi-neoforge-1.21.1-1.3.0.jar`, `Placebo-1.21.1-9.9.4.jar`.

---

## Лише сервер (`8` JAR)
- `AI-Improvements-1.21-0.5.3.jar`
- `alternate_current-mc1.21-1.9.0.jar`
- `incontrol-1.21-10.3.1.jar`
- `krypton_fnp-neoforge-1.21.1-0.2.28.1-1.21.1.jar`
- `lootjs-neoforge-1.21.1-3.7.0.jar`
- `noisium-neoforge-2.3.0+mc1.21-1.21.1.jar`
- `servercore-neoforge-1.5.19+1.21.1.jar`
- `yawp-1.21.1-neoforge-0.6.3-beta4.jar` *(захист арен/хабів)*

---

## Лише клієнт (`23` JAR)
- **Рендер / FPS:** `sodium-neoforge-0.8.13+mc1.21.1.jar`, `sodium-extra-neoforge-0.9.5+mc1.21.1.jar`, `reeses-sodium-options-neoforge-2.2.6+mc1.21.1.jar`, `iris-neoforge-1.8.14-beta.1+mc1.21.1.jar`, `ImmediatelyFast-NeoForge-1.6.15+1.21.1.jar`, `entityculling-neoforge-1.12.2-mc1.21.1.jar`, `moreculling-neoforge-1.21.1-1.0.11.jar`, `BadOptimizations-3.0.1-1.20.6-1.21.8.jar`, `dynamic-fps-3.11.4+minecraft-1.21.0-neoforge.jar`, `particle_core-0.3.3+1.21+neoforge.jar`.
- **Камера, звук і HUD:** `ShoulderSurfing-NeoForge-1.21.1-5.3.1.jar`, `ssrcamerafixes-neoforge-1.21.1-2.2.1.jar`, `AmbientSounds_NEOFORGE_v6.3.11_mc1.21.1.jar`, `CreativeCore_NEOFORGE_v2.13.57_mc1.21.1.jar`, `Presence Footsteps [NEOFORGE]+1.21-1.1.0.jar`, `appleskin-neoforge-mc1.21-3.0.9.jar`, `OverflowingBars-v21.1.1-1.21.1-NeoForge.jar`.
- **Керування та бібліотеки:** `Controlling-neoforge-1.21.1-19.0.7.jar`, `Searchables-neoforge-1.21.1-1.0.2.jar`, `cloth-config-15.0.140-neoforge.jar`, `fzzy_config-0.7.7+fix1+1.21+neoforge.jar`, `kotlinforforge-5.13.0-all.jar`, `puzzleslib-v21.1.66-mc1.21.1+neoforge.jar`.
