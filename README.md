# Arda's Sculks Legacy

将 Arda / IxraPlayer 的 **Arda's Sculks 1.4.3.5（NeoForge 1.21.1）**移植到
**Minecraft 1.12.2 Forge**。原始源码快照：
`f3a0e23e6294d12a940755c2af2b4becade970d6`。

## 安装

需要 Minecraft 1.12.2、Forge 14.23.5.2859 或更新的 1.12.2 Forge，以及
**Farmer's Future Delight（FFD）1.6.1 或更新版本**。将 FFD 和本模组的发布 JAR
一起放入 `mods`，客户端和服务端均安装。游戏使用 Java 8。

FFD 模块化配置对配方、掉落、结构和运行时功能的影响，见
[FFD 依赖与配置审计](docs/FFD_DEPENDENCY_AUDIT.md)。

保留原命名空间 `sculks_of_arda`。现代原版方块、物品、声音、幽匿粒子、锻造台与
高炉接入 FFD；不打包 FFD 的代码和 Minecraft 资源。原 GeckoLib 几何与动画由
本移植的 Java 8 渲染器读取，无需额外安装 GeckoLib。

## 内容

- 原有 246 个方块、90 个独立物品、13 个实体类型和 11 个刷怪蛋。
- 原有装备属性、武器效果、Boss 行为、监守者护甲能力与按键。
- 高级熔炉、深板岩合成器、28 格幽匿箱和八页图文指南。
- 195 个合成配方、22 个加工配方、原掉落表与 21 种语言。
- 幽匿维度、八个生物群系及各自氛围粒子、70 组配置与放置特征、11 个原始结构。
- 原深暗村民职业及交易。
- 原有 11 个创造模式分类、图标和内容顺序。

FFD 1.6.1 缺少原配方需要的铜灯泡，因此另提供
`sculks_of_arda:compat_copper_bulb`，保留红石上升沿切换和比较器功能。
它使用原 AS 深板岩灯贴图；详见[资源移植说明](docs/RESOURCE_PORT.md)。

## 版本适配

原内容按 1.12.2 的注册、网络、库存与区块体系重写。幽匿维度通过 FFD 的现代噪声引擎
执行原 AS 密度图、六维气候群系和地表规则，包含山脊、噪声洞穴与海平面 0 的含水层。
默认保留 Y=-64..319。可在 `config/sculks_of_arda.cfg` 的 `world` 分类启用
`B:legacyHeightMode=true`：使用 Y=0..255，原始地形整体上移64格，海平面变为64；
噪声不缩放，移至255以上的部分裁掉。客户端与服务端须使用相同配置，在生成幽匿维度前确定；
该开关不迁移已有区块。详见[高度模式说明](docs/SCULK_HEIGHT_MODES.md)。
维度 ID 默认 **737**，可在首次创建世界前通过 `config/sculks_of_arda.cfg` 修改。
旧版移植已生成的区块保留，新地形在未生成区块生效；原版高版本存档不能直接用于此移植。

详见[维度与世界生成说明](docs/WORLD_PORT.md)和[资源转换说明](docs/RESOURCE_PORT.md)。

## 构建与验证

构建工具为 Java **25**、Gradle Wrapper 和 RetroFuturaGradle 2.0.3；编译产物为
Java **8** 字节码，Gradle 自动获取 Java 8 编译工具链。

```powershell
.\gradlew.bat '-PffdJar=D:/Github/Farmers-Future-Delight/build/libs/farmers-future-delight-1.6.1.jar' build
```

当前版本为 **1.0.0**，发布文件为 `build/libs/sculks_of_arda-1.0.0.jar`。
`-dev.jar` 用于开发，`-sources.jar` 提供对应源码。编译和运行都需提供实际 FFD JAR：

```powershell
.\gradlew.bat '-PffdJar=D:/Github/Farmers-Future-Delight/build/libs/farmers-future-delight-1.6.1.jar' runClient
.\gradlew.bat '-PffdJar=D:/Github/Farmers-Future-Delight/build/libs/farmers-future-delight-1.6.1.jar' -PportSmoke runServer
.\gradlew.bat '-PffdJar=D:/Github/Farmers-Future-Delight/build/libs/farmers-future-delight-1.6.1.jar' -PclientSmoke runClient
.\gradlew.bat '-PffdJar=D:/Github/Farmers-Future-Delight/build/libs/farmers-future-delight-1.6.1.jar' -PentityClientSmoke runClient
```

`portSmoke` 与 `clientSmoke` 是可选的独立开发测试模组，不进入发布 JAR。
测试分别输出 `ARDA_PORT_SMOKE_OK`、`ARDA_CLIENT_SMOKE_OK` 并自动退出；客户端
额外输出模型检查报告与实际 OpenGL 渲染图至 `build/client-smoke`。
`entityClientSmoke` 在 `build/entity-client/run` 的独立存档中进入幽匿维度，
让三个 BOSS 同场运行 640 tick；实体姿态与材质图由 `clientSmoke` 输出至
`build/entity-render-smoke`。这些测试不会打开用户存档。
首次服务端运行需要使用者自行接受 Minecraft EULA。
本次实测结果见[验证记录](docs/VALIDATION.md)。

原始仓库和 FFD 仓库放在本仓库的相邻目录时，可重建转换结果：

```powershell
py tools/port_content.py
py tools/port_machines.py
py tools/port_tabs.py
py tools/port_entities.py
py tools/port_resources.py
powershell -ExecutionPolicy Bypass -File tools/port_world.ps1
py tools/port_gui.py
py tools/port_villagers.py
py tools/verify_resources.py
```

转换程序接受源目录参数；已生成的数据和全部必要资源均纳入仓库，正常构建不需要
原始仓库。结构分片验证会核对原始坐标、状态和方块实体数据，避免大型 NBT 被 FFD
的读取上限截断。
资源转换需要 Python、Pillow 和 NumPy；球形天空全景也由转换程序从原六面贴图生成。

## 授权

原模组及派生移植遵循 **LGPL-2.1**，见 [LICENSE](LICENSE)。原作者：Arda / IxraPlayer。
开发模板的 MIT 授权保留于 [licenses/Cleanroom-Template-MIT.txt](licenses/Cleanroom-Template-MIT.txt)。
本仓库没有修改 FFD 的源码；FFD 作为独立前置安装。
现代生成接口及含水层适配的 FFD MIT 授权保留于 [licenses/Farmers-Future-Delight-MIT.txt](licenses/Farmers-Future-Delight-MIT.txt)。
模型读取按 GeckoLib 4.7 的坐标和动画规则适配，其授权保留于 [licenses/GeckoLib-4-MIT.txt](licenses/GeckoLib-4-MIT.txt)。
