# RavenMC para Android

App para jugar en **RavenMC** (Minecraft Java 1.21.1 con Cobblemon) desde el celular. Baja sola los mods de Raven Light y se actualiza con la misma lista que el launcher de PC.

Hace falta una cuenta de Microsoft con Minecraft: Java Edition comprado.

## De dónde sale

Es una **versión modificada y no oficial** de [Amethyst](https://github.com/AngelAuraMC/Amethyst-Android) (commit `9423d60`, diciembre de 2026), que continúa [PojavLauncher](https://github.com/PojavLauncherTeam/PojavLauncher), a su vez basado en Boardwalk. Todo el mérito del launcher es de sus autores; ellos no dan soporte a esta versión.

Cambios de RavenMC:
- `app_pojavlauncher/src/main/java/net/kdt/pojavlaunch/raven/RavenLight.java`: instala y actualiza los mods de RavenMC.
- Perfil único de RavenMC, nombre, colores, iconos y pantalla de carga.
- Botones táctiles de Cobblemon (pad, Pokémon inicial, sacar y elegir Pokémon).

## Compilar

GitHub Actions compila la app en cada cambio (pestaña *Actions* → *RavenMC*). Para hacerlo a mano: `./gradlew :app_pojavlauncher:assembleDebug`. El LEEME original está en [README-Amethyst.md](README-Amethyst.md).

## Licencia

[GNU LGPL v3](LICENSE), la misma de Amethyst y PojavLauncher. Los nombres e imágenes de RavenMC no forman parte de esa licencia.

No es un producto oficial de Minecraft. No está aprobado por Mojang ni Microsoft, ni asociado con ellos.
