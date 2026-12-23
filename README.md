# Alfheim EntityRide

A small client mod for Minecraft 1.7.2 with Forge. Since Minecraft 1.9 the client of whoever rides
a boat, a pig or a horse moves it, so it answers at once instead of after a trip to the server.
This mod does the same on 1.7.2, on servers that support it (RustBukkit). On every other server,
and in single player, it sends nothing and changes nothing.

- **Boats** go where your own screen shows them. A 1.7.2 client always worked this out for itself;
  now the server takes its word for it.
- **Saddled, tamed horses** gallop and jump as you steer, at the speed and jump strength of the
  horse, with its potion effects.
- **Saddled pigs** go where you look while you hold a carrot on a stick and the forward key, at once
  at a pig's full speed, and stand still when you let go of the key. They face that way at once and
  walk up whole blocks without jumping, all like a horse. Without the stick the pig goes where it
  likes, and the server moves it.
- **Minecarts** stay with the server, as in 1.9.

Everything else about how vehicles move is still 1.7.2: boats keep their old handling and still break when they hit
something fast. The server checks every move, and moves the vehicle itself when the client says
nothing for a second.

## Installing

1. Install Forge for Minecraft 1.7.2 (built against 10.12.2.1161).
2. Put `alfheim_entityride-1.1-mc1.7.2.jar` into the `mods` folder of the client, and take an older
   version out.

The server needs nothing but a RustBukkit version with this feature. Do not put the mod on a server.

## Building

`build.ps1` makes `build\alfheim_entityride-1.1-mc1.7.2.jar`. It downloads nothing. It needs JDK 8
and a checkout of `Baritone1.7` beside this folder that has been built once, which has the
Minecraft and Forge classes and the renaming tool:

```powershell
.\build.ps1
```

`-Toolkit`, `-Jdk` and `-GradleCache` give other places for them.

## The code

`EntityRide` is the mod and the messages, `Driver` moves the vehicle. The messages on the plugin
channel `RB|EntityRide` are described in RustBukkit's `rust/ENTITYRIDE.md`. The first one carries a
version; raise it on both sides when a message changes.
