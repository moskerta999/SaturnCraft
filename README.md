# MojoLauncher (MJLauncher)

**MojoLauncher** is a high-performance Android launcher for **Minecraft: Java Edition**, fork/based on [PojavLauncher](https://github.com/PojavLauncherTeam/PojavLauncher).

---

## Features
- **Full Version Support:** Launch almost any version from early classic/indev (`rd-132211`) up to modern snapshots and releases.
- **Modding Support:** Native support for modloaders like **Forge**, **Fabric**, and optimization mods like **OptiFine**.
- **Optimized JRE & JNI:** Custom native hooks, JRE launcher integrations, and high-performance rendering components (`glfw`, `sdl`, `mojoexec`).

---

## Building from Source

To build the debug APK locally:

```bash
./gradlew :app_mojo:assembleDebug
```

For Windows users:
```cmd
.\gradlew.bat :app_mojo:assembleDebug
```
*(Ensure submodules like `mojoexec`, `sdl`, and `glfw` are properly initialized in `app_mojo/src/main/jni/`)*

---

## Community & Links
- **GitHub Actions / CI:** [Workflows](https://github.com/MojoLauncher/MojoLauncher/actions)
- **Discord:** [Join our community](https://discord.gg/VHdwQFsaGX)
- **Google Play:** [Get it on Google Play](https://play.google.com/store/apps/details?id=git.artdeell.mjlaunch)
