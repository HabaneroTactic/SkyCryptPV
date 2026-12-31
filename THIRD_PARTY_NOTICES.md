# Third-party notices

SkyCrypt PV's own code is all rights reserved (see `LICENSE`). It builds on these projects, which keep their own licenses:

| Project | How it's used | License |
| --- | --- | --- |
| [SkyCrypt](https://github.com/SkyCryptWebsite/SkyCrypt-Frontend) | The website shown in the viewer (sky.shiiyu.moe). **Not bundled**: the mod only loads the public site, like a browser. Unofficial; not affiliated with the SkyCrypt team. | AGPLv3 (site code), MIT (brand assets) |
| [Rinku](https://github.com/Keksuccino/Rinku) by Keksuccino, based on [MCEF](https://github.com/CinemaMod/mcef) by ds58 and the CinemaMod Group | Embedded browser library. Required dependency, **not bundled**. | LGPL-2.1 |
| [java-cef (JCEF)](https://github.com/chromiumembedded/java-cef) | Part of Rinku, not bundled. | BSD-3-Clause |
| [Chromium Embedded Framework](https://bitbucket.org/chromiumembedded/cef) and [Chromium](https://www.chromium.org/) | Downloaded by Rinku on its first launch into `rinku-libraries/`. Not part of this mod, and this mod doesn't download it. | BSD-3-Clause and others (see the licenses in that folder) |
| [Inter](https://github.com/rsms/inter) and [Pixelify Sans](https://github.com/eifetx/Pixelify-Sans) | Fonts in the settings screen, bundled in `assets/skycrypt-pv/font/` with their licenses. | OFL-1.1 |
| [Fabric API](https://github.com/FabricMC/fabric) | Required dependency, not bundled. | Apache-2.0 |
| [Mod Menu](https://github.com/TerraformersMC/ModMenu) | Optional integration, not bundled. | MIT |

Hypixel and SkyBlock are trademarks of Hypixel Inc. This project is not affiliated with Hypixel or Mojang.
