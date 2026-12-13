# Deployment Targets & Dependencies (`swampwanderer`)

All local paths are configured centrally in [project_config.json](../../../../scripts/project_config.json) and [javac_classpath.txt](../../../../scripts/javac_classpath.txt).

## Build & Deployment Targets
- **Primary mod JAR:** `./swampwanderer-neoforge-1.21.1-1.0.0.jar`
- **PrismLauncher instance:** `C:\Users\Max\AppData\Roaming\PrismLauncher\instances\vst_modpack (3)\minecraft\mods\swampwanderer-neoforge-1.21.1-1.0.0.jar`
- **Distribution ZIP:** `C:\Users\Max\Documents\MineCraft\vst_modpack (3).zip` (`vst/minecraft/mods/swampwanderer-neoforge-1.21.1-1.0.0.jar`, automatic `.bak` created before update)

## Key Modpack Compile & Runtime Dependencies (`NeoForge 21.1.268`, MC `1.21.1`)
- **GeckoLib:** `geckolib-neoforge-1.21.1-4.9.6.jar` (3D entity/item models & animations)
- **Curios API:** `curios-neoforge-9.6.1+1.21.1.jar` (`ForgottenCrownMaskCurioRenderer`)
- **Epic Fight (optional):** `epic-fight-21.17.3.1-mc1.21.1-neoforge.jar` (`EpicFightCompat`, `EpicFightClientCompat`, `EpicFightSkillBridge`)
- **Weapons of Miracles (optional):** `WeaponsOfMiracles-2.0.178.jar` (active/passive skills integrated into `ProgressionScreen`)
- **Iron's Spells 'n Spellbooks (optional):** `irons_spellbooks-1.21.1-3.16.4.jar` + `irons_lib-1.21.1-2.4.0.jar` (`IronsSpellbooksCompat`)
- **JEI (optional):** `jei-1.21.1-neoforge-19.64.0.455.jar` (`SwampJeiPlugin` exclusion areas for custom inventory tabs)

## Compile-Time AccessTransformers (`build/at_classes`)
Because the project compiles directly with `javac` (without Gradle), `scripts/build_refactor.py` reads `neoforge-21.1.268-client.jar` and generates patched compile-time class headers in `build/at_classes/` matching `src/main/resources/META-INF/accesstransformer.cfg` (`Slot.x`, `Slot.y`, `AbstractContainerScreen.imageWidth/imageHeight/leftPos/topPos`) plus a compile-time `org.jetbrains.annotations.Nullable` stub. `build/at_classes/` is never packaged into the output JAR (`package_refactor.py` packages only `build/classes/` and `src/main/resources/`).
