# Polymorphic Mekanism

**This compatibility mod brings [Polymorph](https://www.curseforge.com/minecraft/mc-mods/polymorph) recipe selection to [Mekanism](https://www.curseforge.com/minecraft/mc-mods/mekanism)'s Formulaic Assemblicator, QIO, and Robit.**

**You can select and save conflicting recipes in the Formulaic Assemblicator. Turn off automatic mode before changing the selected recipe.**

![image](https://media.forgecdn.net/attachments/description/1781223/description_8c271104-bc2e-43c6-80ca-493ffb6bea11.png)

**The QIO Dashboard has three crafting windows, each of which can switch between conflicting recipes independently.**

![image](https://media.forgecdn.net/attachments/description/1781223/description_d10b336d-4d4b-4d60-a397-c5d19fafcdc9.png)

**The Robit's Crafting Table is already compatible with Polymorph. This mod also adds recipe selection to the Robit's Furnace.**

![image](https://media.forgecdn.net/attachments/description/1781223/description_fe8cfce6-f447-4341-9e38-93dee3b09447.png)

## Features

| Integration | Function |
| --- | --- |
| Formulaic Assemblicator | Select between conflicting recipes. The selected recipe is saved when encoding a formula, and remains selected when that formula is used in another Formulaic Assemblicator. |
| QIO Crafting | Supports the QIO Dashboard and Portable QIO Dashboard. Each of the three crafting windows saves its selection independently, and the button moves with the native window. |
| Robit Furnace | Select between conflicting smelting recipes. Switching recipes for the same input preserves smelting progress, and the selection is saved with the Robit. |

Polymorph natively supports the Robit Crafting Table. This mod only provides additional integration for the Robit Furnace.

## Building from Source

This branch targets Minecraft 1.20.1 with Forge 47.2.0, Mekanism 10.4.15.75 and Polymorph 0.49.10. Development runs include JEI 15.2.0.27. Use JDK 17 and the Gradle Wrapper in the project root. The first build downloads dependencies.

Windows PowerShell:

```powershell
.\gradlew.bat build
```

Linux / macOS:

```sh
sh ./gradlew build
```

The release jar is written to `build/libs/polymek-1.0.2.jar`. Its name uses `mod_id` and `mod_version` from `gradle.properties`.

### Development-only GameTests and test recipes

GameTest code and the deliberately conflicting recipes used for manual testing live in the standard `test` source set under `src/test`. Development runs (`runClient`, `runServer`, `runGameTestServer`) load that source set, while `build` packages only `src/main`, so the test recipes are never included in the jar under `build/libs/`.

Run `./gradlew runGameTestServer` to execute the GameTests. The Forge development runs keep their worlds in separate directories under `build/run-forge-1.20.1`. Run `genIntellijRuns` and reload the Gradle project to regenerate IntelliJ IDEA launch configurations.

## License

This project is licensed under the [MIT License](LICENSE). Copyright belongs to Lost Myself. Third-party dependencies are licensed under their respective terms.
