# HBM's NTM: Experimental

A fork of [HBM's Nuclear Tech Mod](https://github.com/HbmMods/Hbm-s-Nuclear-Tech-GIT) for Minecraft 1.7.10, built around space travel: the Kerbol system (Kerbin, the Mun, Grav), orbital stations, rockets and the machines needed to get there.

This is a separate mod. Its worlds are not compatible with the original NTM, other forks or older builds of this fork: switching to it, or updating it, means starting a new world.

[HBM's NTM: Experimental Discord](https://discord.gg/3Du6QZksaV)

[Official NTM Wiki](https://nucleartech.wiki/wiki/Main_Page) - describes the original mod. Things this fork added or changed are covered by the in-game manual.

[Bobcat's Blog (the blag)](https://hbmmods.github.io/), you can find lengthy yapping, upcoming features and some secrets here.

## Downloading pre-compiled versions from GitHub

Simply navigate to "Releases" on the right side of the page, download links for the compiled JAR as well as the corresponding source code are under the "Assets" category below the changelog. `HBM-NTM-Experimental-<version>.jar` is the mod file, the `-dev` and `-src` jars are only needed for development. Make sure to review all changelogs when updating!

## Using in your project

This fork has no Maven repository. Instead, every release carries a deobfuscated `-dev` jar for use in a ForgeGradle workspace and a `-src` jar with the matching sources. Download both into the `libs` folder of your project and reference them in your Gradle buildscript:

```groovy
dependencies {
	def ntmVersion = "1.0.27_X5902" // Change this value according to the release you wish to use

	implementation files("libs/HBM-NTM-Experimental-${ntmVersion}-dev.jar")
}
```

Attach the `-src` jar to the dev jar in your IDE to browse the sources.

## Building from source

Tired of waiting until the next version comes out? Here is how to compile the very newest version yourself:

 1. Make sure you have JDK 8 installed. If not, download it from [adoptium.net](https://adoptium.net/temurin/releases?version=8). Newer JDKs will not work: if you have several installed, point `JAVA_HOME` to JDK 8.
 2. If you don't have git installed, download and install it from [here](https://git-scm.com/downloads). On Windows, run the commands below in "Git Bash".
 3. Download the source code and build the mod:
 ```bash
     git clone https://github.com/detree05/Hbm-s-Nuclear-Tech-Experimental-GIT.git
     cd Hbm-s-Nuclear-Tech-Experimental-GIT
     ./gradlew build
 ```
 4. The mod file is `build/libs/HBM-NTM-[<version>].jar`. You can install it like any other mod by putting it into your mods directory.

## Contributing
If you want to make some changes to the mod, follow this guide:
1. Follow steps 1-3 from the *Building from source* section (the build itself is optional).
2. Set up the Forge decompilation workspace once:
```bash
    ./gradlew setupDecompWorkspace
```
3. Run the game straight from the sources: `./gradlew runClient` starts a client and `./gradlew runServer` a dedicated server, both using the `eclipse` folder as their game directory.
4. Read [CONTRIBUTING.md](CONTRIBUTING.md) before opening a pull request. Every change has to be tested on both a client and a dedicated server.

### Necessary for Eclipse users
1. Generate eclipse files
```bash
    ./gradlew eclipse
```
2. Switch to the **eclipse** folder inside your directory as a workspace.
3. If necessary, make sure that Eclipse is using the JDK8.
   * On Linux, enter Windows>Preferences>Java>Installed JREs.
      * Click search to navigate to /usr/lib/jvm and open it. Select the Java 8 JDK (e.g., java-8-openjdk).
      * Afterwards, enter Execution Environment, select JavaSE-1.8, and select the jre listed as a **[perfect match]**
   * On Windows, you may need to set your JAVA_HOME.
      * Search for Environment Variables and click Edit the System Environment Variables.
      * Click Environment Variables. Click new under System Variables.
      * Enter **JAVA_HOME** under Variable Name and enter the path to your JDK 8 under Variable Value (e.g., C:\Program-Files\Java\jdk1.8.0_102).
      * In Eclipse, now enter Windows>Preferences>Java>Installed JREs.
      * Click **Add Standard VM**; in the JRE home, navigate to the directory where the JDK is installed, then click finish and select it.
4. Code!

## Contributing animations
Weapon animations in NTM are stored in JSON files, which are used alongside OBJ models to produce high quality animations with reasonable filesizes. Import/Export Blender addons are available for versions 2.79, 3.2, and 4.0 in `tools`, and they should function reasonably well in newer versions as well. See the comments in the header of the export scripts for usage instructions.

## Compatibility notice
NTM has certain behaviors intended to fix vanilla code or to increase compatibility in certain cases where it otherwise would not be possible. These behaviors have the potential of not playing well with other mods, and while no such cases are currently known, here's a list of them.

### Thermos
Thermos servers (along with its forks such as Crucible) have a "performance" feature that causes all tile entity ticking to slow down if there's no player present in the same chunk. For obvious reasons, this will heavily impact machines and cause phantom issues that, not having knowledge of this "performance" feature, are near impossible to diagnose. By default, NTM will crash on servers running the Thermos base code and print a lengthy message informing server owners about this "performance" feature as well as how to fix the issues it causes. The error message is printed in plain English on the top of the crash log, failure to read (as well as understand) it will leave the server inoperable.

### Shaders
Shaders (loaded by either Optifine, Iris or otherwise) will in all likelihood break when a gun is held. This is because guns need to skip vanilla's first person item setup for the rendering, however shaders apparently use the setup step for setting certain GL states, and skipping that will break rendering. [Shader Fixer](https://modrinth.com/mod/shader-fixer) is a mod with various fixes, among which is explicit compatibility for NTM's guns.

### Optifine
One of the most common "performance" mods on 1.7.10, Optifine, achieves an increase in performance by breaking small things in spots that are usually hard to notice, although this can cause severe issues with NTM. A short list of problems, along with some solutions, follows:
* Get rid of Optifine and use one of the many [other, less intrusive performance mods](https://gist.github.com/makamys/7cb74cd71d93a4332d2891db2624e17c).
* Blocks with connected textures may become invisible. This can be fixed by toggling triangulation (I do not know what or where this setting is, I just have been told that it exists and that it can fix the problem) or multicore chunk rendering (same here).
* Entity "optimization" has a tendency to break chunkloading, this is especially noticeable with missiles which rely heavily on chunkloading to work, causing them to freeze mid-air. It's unclear what setting might fix this, and analysis of Optifine's source code (or rather, lack thereof) has not proven useful either.

### Angelica
In older versions, Angelica caused issues regarding model rendering, often times making 3D models transparent. Ever since the switch to VBOs, models work fine. Another issue was blocks with connected textures not rendering at all, but this too was fixed, meaning as of time of writing there are no major incompatibilities known with Angelica. However there a few minor issues that persist, but those can be fixed:
* Often times when making a new world, all items appear as white squares. Somehow, scrolling though the NEI pages fixes this permanently
* Reeds will render weirdly, this is an incompatibility with the "Compact Vertex Format" feature. Disabling it will make reeds look normal. Alternatively, reed rendering can be disabled by using `/ntmclient set RENDER_REEDS false`, which works around the issue by not rendering the underwater portion of reeds at all.

### Celestial sky
The overworld (Kerbin), the Mun, Grav and orbit all use NTM's own sky renderer. It draws the sun and the other bodies of the Kerbol system where their orbits actually put them, along with orbital stations and satellites, and it takes the sky colour from the composition of the atmosphere and darkens it during eclipses. Unlike in the original mod, the sky is not a cosmetic extra here: it shows the same orbital and atmospheric state that the rest of the space content runs on, and a vanilla sky would show a sun and moon that match none of it. For that reason, the sky can't be turned off: the old `1.31_enableSkyboxes` option has been removed.

Minecraft can only have one sky renderer per dimension. A mod that installs its own renderer on one of these dimensions takes priority over NTM's and replaces the celestial sky there.

### Custom world provider
A world provider is a piece of code that minecraft can load to determine certain aspects of how the world should be handled, like light levels, sky color, day/night cycle, etc. The overworld is Kerbin in this fork, so NTM always replaces the overworld's world provider with its own. Unlike in the original mod, this can't be disabled (the `1.32_enableImpactWorldProvider` option is gone). Mods that replace the overworld's world provider themselves, such as Hardcore Darkness, are likely to conflict with it.

### Dimension and biome IDs
The Mun, Grav and orbit are separate dimensions with the IDs `413015`, `413026` and `-413`. If they clash with another mod's dimensions, they can be changed in the `19_dimensions` category of the config. The celestial biomes use the fixed biome IDs 111 to 125. By default, the game crashes on start if another mod uses one of them, which can be disabled with the config option `1.94_crashOnBiomeConflict` (the other mod's biome with that ID is then overwritten by NTM's).

### Chunk loading
Machines never keep chunks loaded by themselves, use a chunk loading mod to keep a base running while nobody is around. Entities that fly across the world, such as missiles, still load chunks along their path while they are in flight.

### Stat re-registering
An often overlooked aspect of Minecraft is its stats, the game keeps track of how many of an item were crafted, placed, broken, etc. By default, Minecraft can only handle vanilla items, modded items would not show up in the stats window. Forge does little to fix this, and since NTM has to keep track of certain things (such as the use of an acidizer for spawning Mask Man) it will run its own code which re-registers all stats for all modded items. In the event that re-registering causes issues, or another mod already does this better already, this behavior can be disabled with the config option `1.33_enableStatReRegistering`.

### Keybind overlap
An often annoying aspect of modded Minecraft is its keybinds. Even though multiple binds can be assigned the same key, all but one will show up as "conflicting" and only the non-conflicting one will work. Which one this is is usually arbitrary, and there is no reason to have such limitation. Often times keybinds are only applicable in certain scenarios, and a commonly found degree of overlap is within reason. Therefore, NTM will run its own key handling code which allows conflicting keybinds to work. If there should be any issues with this behavior, it can be disabled with the config option `1.34_enableKeybindOverlap`.

### Render distance capping
There is a common crash caused by Minecraft's render distance slider going out of bounds, this usually happens when uninstalling a mod that extends the render distance (like Optifine) or when downgrading the Minecraft version (newer versions have higher render distance caps). To prevent crashes, the mod will attempt to decrease the render distance if it's above 16 unless Optifine is installed. If this behavior is not desired (for example, because another mod that allows higher render distance is being used), it can be disabled with the config option `1.25_enableRenderDistCheck`.

### Log spam caused by ComparableStack
In some modpacks (exact mods needed to replicate this are unknown), it's possible that invalid registered items may cause problems for NEI handlers. To prevent crashes, the ComparableStack class used to represent stacks will default to a safe registered item, and print a log message. In certain situations, this may cause dozens of errors to be printed at once, potentially even lagging the game. If that happens, the log message (but not the error handling) can be disabled with the config option `1.28_enableSilentCompStackErrors`.

### Sound system limit
By default, the sound system only allows a limited amount of sounds to run at once (28 regular sounds and 4 streaming sounds), this causes issues when there's many machines running at once, since their looped sounds will constantly interrupt each other, causing them to immediately restart, which in some isolated cases has proven to cause massive lagspikes. To prevent this, NTM will increase the sound limit to 1000 regular sounds and 50 streaming sounds, this can be disabled with the config option `1.39_enableSoundExtension`.

# License
This software is licensed under the GNU Lesser General Public License version 3. In short: This software is free, you may run the software freely, create modified versions, distribute this software and distribute modified versions, as long as the modified software too has a free software license (with an exception for linking to this software, as stated by the "Lesser" part of the LGPL, where this may not be required). You win this round, Stallman. The full license can be found in the `LICENSE` and `LICENSE.LESSER` files.
