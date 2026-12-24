# Alfheim EntityRide

A small client mod for Minecraft 1.7.2 with Forge. Since Minecraft 1.9 the client of whoever rides
a boat, a pig or a horse moves it, so it answers at once instead of after a trip to the server.
This mod does the same on 1.7.2, on servers that support it (RustBukkit). On every other server,
and in single player, it sends nothing and changes nothing.

- **Boats** answer the keys at once, with the numbers of Minecraft 1.9: up to 8 blocks a second, half
  of that after a third of a second, and they stop as fast. They go where you look: W ahead, S back,
  A and D sideways. This needs RustBukkit 1.1.1 or newer; on an older one boats keep the slow handling
  of 1.7.2.
- **Saddled, tamed horses** gallop and jump as you steer, at the speed and jump strength of the
  horse, with its potion effects.
- **Saddled pigs** go where you look while you hold a carrot on a stick and the forward key, at once
  at a pig's full speed, and stand still when you let go of the key. They face that way at once and
  walk up whole blocks without jumping, all like a horse. Without the stick the pig goes where it
  likes, and the server moves it.
- **Minecarts** stay with the server, as in 1.9.

Everything else about how vehicles move is still 1.7.2: boats still crawl on land and break when they
hit something fast. The server checks every move, and moves the vehicle itself when the client says
nothing for a second.

## Installing

1. Install Forge for Minecraft 1.7.2 (built against 10.12.2.1161).
2. Put `alfheim_entityride-1.2-mc1.7.2.jar` into the `mods` folder of the client, and take an older
   version out.

The server needs nothing but a RustBukkit version with this feature. Do not put the mod on a server.

## Building

`build.ps1` makes `build\alfheim_entityride-1.2-mc1.7.2.jar`. It downloads nothing. It needs JDK 8
and a checkout of `Baritone1.7` beside this folder that has been built once, which has the
Minecraft and Forge classes and the renaming tool:

```powershell
.\build.ps1
```

`-Toolkit`, `-Jdk` and `-GradleCache` give other places for them.

## The code

`EntityRide` is the mod and the messages, `Driver` moves the vehicle, `BoatHandling` is how a boat
handles. EntitySpeed-1.7.2 has the same `BoatHandling` file; change both. The messages on the plugin
channel `RB|EntityRide` are described in RustBukkit's `rust/ENTITYRIDE.md`. The first one carries a
version; raise it on both sides when a message changes.
