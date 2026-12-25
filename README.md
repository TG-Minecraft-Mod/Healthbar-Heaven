# Healthbar Heaven

Health bars above every mob and player, in eight styles. Animals, neutral mobs, monsters and players can each have their own look.

A client-side Minecraft mod for Fabric, Quilt, Forge and NeoForge.

## Screenshots

![Every group has its own look](docs/images/gallery-1-world.png)
*Every group has its own look — hearts for animals, segments for neutral mobs, bars for monsters.*

![Mix the styles](docs/images/gallery-2-styles.png)
*Mix the styles — the same camp with other styles picked.*

![Simple settings](docs/images/gallery-3-simple.png)
*Simple settings — style, colour, height and size, with a live preview.*

![Advanced settings](docs/images/gallery-4-advanced.png)
*Advanced settings — a tab for each group, and every option.*

## Install

1. Download the JAR that matches your loader and Minecraft version from [Releases](../../releases).
2. Put that one JAR in your client's `mods` folder.

| Your loader | Minecraft | File name contains |
|---|---|---|
| Fabric or Quilt | 1.14 to 1.21.11 | `fabric-quilt` and `mc1.14-1.21.11` |
| Fabric or Quilt | 26.1 to 26.4.1 | `fabric-quilt` and `mc26.1-26.4.1` |
| NeoForge | 1.20.2 to 26.4.1 | `neoforge` |
| Forge | 1.12.2 | `forge` and `mc1.12.2` |
| Forge | 1.16.5 | `forge` and `mc1.16.5` |
| Forge | 1.17.1 to 1.20.4 | `forge` and `mc1.17.1-1.20.4` |
| Forge | 1.20.6 to 26.4.1 | `forge` and `mc1.20.6-26.4.1` |

Fabric API and QSL are not needed. Servers do not need the mod. There is no Forge file for 1.13 to 1.15.

## Use

Press **;** in a world to open the settings, or open them from Mod Menu on Fabric and Quilt. The preview shows every change, and changes save by themselves.

- **Simple** has the main choices for each group, and when bars appear.
- **Advanced** adds width, opacity, any colour, names, numbers, far-away behaviour and reset buttons.

## Settings file

Everything in the menu is stored in `config/healthbar_heaven.properties`. Close Minecraft before editing it by hand.

| Setting | Default | What it does |
|---|---|---|
| `enabled` | `true` | Turns all bars on or off |
| `when` | `ALWAYS` | `ALWAYS`, `HURT`, `LOOKING` or `FIGHT` |
| `distance` | `32` | How far away bars appear, 8 to 64 blocks |
| `max_bars` | `30` | Most bars at once, 5 to 60 |
| `show_self` | `false` | Your own bar in third person |
| `show_bosses` | `false` | Bars on the ender dragon and the wither |
| `angry_is_hostile` | `true` | Angry mobs use the hostile look |
| `damage_numbers` | `true` | Floating numbers after a hit |
| `damage_trail` | `true` | White trail after a hit |
| `fade_far` | `true` | Fades bars that are far away |
| `keep_size_far` | `false` | Keeps far bars readable |

The four groups are `passive`, `neutral`, `hostile` and `player`. Each has these keys, for example `hostile.style`:

| Key | Values |
|---|---|
| `shown` | `true` or `false` |
| `style` | `BAR`, `SEGMENTS`, `HEARTS`, `ICONS`, `RING`, `NUMBER`, `DOTS` or `FRAME` |
| `color` | A colour code such as `E8433F` |
| `color_by_health` | `true` changes the colour as health drops |
| `height` | Blocks above the head, 0 to 1.5 |
| `size`, `width` | 0.5 to 1.7, and 0.6 to 1.6 |
| `opacity`, `back_opacity` | 0.2 to 1, and 0 to 1 |
| `show_name`, `show_number` | `true` or `false` |

## Known limits

- Bars do not show through walls.
- Servers with their own mob health can show a different number in the mob's name than the bar does.
- Another mod that draws health bars will show its own next to these.

## Build from source

You need Windows and JDK 25 (Eclipse Temurin), with `JAVA_HOME` pointing to it. The script downloads the Minecraft versions it compiles against, so the first run takes longer.

```powershell
.\build.ps1
```

The JARs are written to `jars/`.

| Folder | Contents |
|---|---|
| `core/` | Bars, settings and the menu, without any Minecraft code |
| `game/` | The one Minecraft source, compiled once per version group (see the `//#if` lines) |
| `fabric/`, `fabric-old/`, `forge/`, `forge-common/`, `neoforge/` | Loader entry points and metadata |
| `forge-1.12.2/` | The 1.12.2 version |
| `stubs/` | Empty stand-ins for loader classes, used only to compile |
| `build/` | The build tool and a check for missing game code |
| `test/` | Tests for `core/` |

## Help

Found a bug or have an idea? [Open an issue](../../issues/new/choose).

## Credits and license

Made by TG. Released under the [MIT License](LICENSE).

NOT AN OFFICIAL MINECRAFT PRODUCT. NOT APPROVED BY OR ASSOCIATED WITH MOJANG OR MICROSOFT
