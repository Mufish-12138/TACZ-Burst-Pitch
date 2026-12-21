# TaCZ Burst Pitch Falloff / TaCZ 连发音效衰减

Mufish · 1.2.0+fabric.26.4 · 客户端模组

连射时分阶段调整枪声的音高和音量。默认停火超过 400 毫秒后，下一发恢复原音。可在 `config/tacz_burst_pitch-client.toml` 中调整连射重置时间、消音枪声处理和同时播放的枪声数量。

## 版本与安装

- **main** — Minecraft 26.4，Java 25，Fabric Loader 0.20.1 或更高版本。
- **[1.20.1](https://github.com/Mufish-12138/TACZ-Burst-Pitch/tree/1.20.1)** — Minecraft 1.20.1 Forge 旧版源码与构建说明。

在 26.4 客户端安装 TaCZ Refabricated 1.2.0+ 和 Forge Config API Port 26.4.2+，将本模组的 JAR 放入实例的 `mods` 目录。

## 从源码构建

使用 Windows、PowerShell 7 和 JDK 25。构建脚本读取本地游戏文件，请先启动一次装有上述依赖的 Fabric 实例。脚本使用 Fabric Loader 0.20.1 和 Sponge Mixin 0.17.5+mixin.0.8.7。

将以下示例中的路径和实例名替换为实际值。游戏根目录需包含 `libraries` 和 `versions`，实例目录 `versions/<实例名>/` 下需有同名 JSON、JAR 和 `mods` 文件夹。

```powershell
./build.ps1 -GameRoot 'D:/Games/.minecraft' -Version 'Fabric-26.4' -Jdk 'C:/Java/jdk-25'
```

已设置 `JAVA_HOME` 时可省略 `-Jdk`。产物为 `build/libs/TaczBurstPitch-1.2.0+fabric.26.4.jar`。
