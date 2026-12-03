# Chain Binder — Forge 1.20.1

Tame anything. Vanilla mobs, modded mobs, mobs this code has never heard of.

## The staff

**Staff of Binding** (craft: 2 echo shards + 2 chains + blaze rod, or grab it from the
Tools & Utilities creative tab).

Right-click the ground and the staff plants itself. From then on, for 60 seconds by default:

* coloured pulses ripple outward across the terrain, a new colour each wave, following the shape of
  the ground rather than floating in a flat disc;
* every mob the wave reaches inside **50 blocks** gets chained — real chain geometry wraps the mob
  and spikes into the ground under it;
* chained mobs cannot move and **cannot land a hit on you even if you stand inside their hitbox**.
  Freezing is done three ways at once (AI off, motion zeroed every tick, damage events cancelled),
  because modded mobs often move and hit from their own tick code instead of through vanilla's
  goal system — that is exactly what makes other "tame anything" mods leak.

Right-click the planted staff (or hit it) to pull it free early. Mobs stay chained for 5 more
seconds after that, which is your window.

## Taming

Right-click a chained mob **with the staff**. A UI opens:

* **Mountable: yes / no** — your call, per mob.
* **Follows you: yes / no**.
* **Back height** and **Back offset** sliders, pre-filled by an automatic guess.
* **Auto** button to go back to the guess.

### How "the back" is worked out

There is no way to ask an arbitrary mod's model which bone is a spine, so the mod reads the mob's
own collision shape instead: wide-and-low bodies (ravager, spider, modded beasts) seat you at 80% of
their height and slightly back of centre; horse-shaped at 74%; very tall things at 60% so you sit on
the shoulders rather than the skull. Then the two sliders let you nudge it to the pixel, and the
value is saved on that individual mob. The rider position is applied on the server **and** mirrored
to your client, so the camera and your real position agree — the usual source of rubber-banding when
riding mobs that were never meant to be ridden.

Mount with an **empty hand, right-click**. **Sneak + right-click** reopens the settings UI (including
a **Release** button). **Sneak** while riding to get off.

### Riding

Steering works through the same input route vanilla horses use, so it needs nothing from the mob
itself. Flying mobs and aquatic mobs are detected automatically and get full vertical control: look
up or down to climb and dive, jump key to rise. Ground mobs jump with the jump key and auto-hop
one-block ledges. Speed comes from the mob's own movement-speed attribute (tunable in the config).

### Abilities

* **R** — use the tamed mob's ability.
  * Riding it: fires its actual attack — ghast fireballs, blaze volleys, wither skulls, shulker
    bullets, enderman blink (it takes you with it), creeper ignite, anything implementing vanilla's
    ranged-attack interface, otherwise a real melee swing with that mob's own damage and effects.
  * Not riding it: hands it the thing you are looking at as a target, so **the mob's own AI fires
    its own abilities** — breath attacks, spells, summons, whatever a mod gave it. This is the part
    that makes modded abilities work without the mod knowing this mod exists.
* **V** — stand down: all your tamed mobs within 48 blocks drop their targets.

### No aggro on you

Three layers, so modded mobs can't slip through:

1. target changes that would point at you are cancelled;
2. any target that is already you is cleared every tick;
3. damage from a mob you own to you is cancelled outright — this catches mobs that damage you
   directly in their own tick without ever "targeting" anything.

Your tamed mobs also won't fight each other, and you can't swat your own pet by accident unless you
are sneaking. **Everything you have not tamed still behaves exactly as normal and will still kill
you.**

## Config

`config/chainbinder-common.toml` — radius, pulse duration, cooldown, boss binding on/off, whether
chains hold flyers in mid-air, tame cap per player, ride speed multipliers, chain rendering on/off.

## Building

No gradle wrapper is bundled (its jar is a binary). Either:

**A.** Install Gradle 8.1.1+ and JDK 17, then in this folder:
```
gradle build
```

**B.** Download the official Forge 1.20.1 MDK, copy its `gradlew`, `gradlew.bat` and `gradle/`
folder in here, then:
```
./gradlew build
```

The jar lands in `build/libs/`. `gradle runClient` launches a test instance.

## Notes / where to extend

* Taming state lives in each entity's Forge persistent data (`ForgeData`), so it survives reloads
  and needs no mixins and no per-mob support code.
* Mobs that hard-override `positionRider` for their own passengers may fight the rider offset; the
  sliders usually absorb it.
* An entity preview in the taming UI is an easy addition —
  `InventoryScreen.renderEntityInInventoryFollowsMouse` inside `TameScreen.render`.
