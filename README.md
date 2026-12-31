# ManosabaMagic

《魔法少女的魔女审判》的非官方粉丝作品，面向 Minecraft 1.21.1 / NeoForge。项目已停止维护，免费公开最后的开发快照，不提供正式发行包。

模组实现了角色魔法、魔女因子、画中画和时间线等机制。绘画识别使用随源码附带的 ONNX 模型，训练与验证脚本见[绘画识别仓库](https://github.com/rubbish-picker/MC-ManosabaMagic-zedu-painting-public)。

## 从源码构建

使用 JDK 21。项目通过本地目录解析以下两个依赖，请将对应文件放入 `run/mods/`，不要提交到 Git：

- `ldlib2-neoforge-1.21.1-2.2.8-all.jar`（运行时也需要 LDLib2）
- `sodium-neoforge-0.6.13+mc1.21.1.jar`（编译依赖）

在仓库根目录运行 `.\gradlew.bat build`（Windows）或 `./gradlew build`（Linux/macOS）。构建产物位于 `build/libs/`。开发环境使用 NeoForge 21.1.219。

## 可选的 AI 功能

服务端可通过 `src/main/python/` 中的脚本调用外部模型。默认 Python 命令为 `python`，服务密钥留空。启用前请检查服务端配置中的解释器、提供商和请求地址。相关玩家输入或图像可能发送给第三方服务，可能产生费用。不要把真实配置或密钥提交到仓库。

## 署名与许可

贡献者：rubbish-picker、Silining。项目代码采用 [AGPL-3.0-only](LICENSE)。Gradle Wrapper 保留其 Apache-2.0 许可；第三方依赖按其各自许可证使用。

本项目与原作官方、Mojang 或 Microsoft 无隶属或授权关系。代码许可不授予原作角色、商标或第三方素材的权利。发布相关二创作品前请阅读[原作二创指南](https://manosaba.com/guidelines)。
