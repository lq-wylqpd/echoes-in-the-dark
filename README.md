# Echoes in the Dark / 《暗夜回声》

![Logo](logo.png)

**Author / 作者**: `LQ丶` (`lq.wylqpd`)  
**Minecraft / Loader**: `1.20.1` · **Forge** (`47+`, NeoForge 1.20.1 compatible) · **Standalone** (zero library dependencies required)  
**License / 协议**: `MIT`  
**Mod ID**: `blind_perception`

> Visual and gameplay inspiration credited to ***Scanner Sombre*** — the classic LiDAR point-cloud cave exploration indie game by Introversion Software.  
> 视觉与玩法灵感致敬经典 LiDAR 点云探洞独立游戏 ***《Scanner Sombre》***。

---

## 中文简介

**《暗夜回声》（Echoes in the Dark）** 将 Minecraft 的世界转化为纯粹的非视觉感官体验。进入暗夜感知状态后，远处的一切都会沉入黑暗，没有常规意义上的“可见半径”——你需要凭借**触觉接触面、听觉空间声呐，以及盲杖发射的静态点云记忆**在方块世界中探索与生存。

### 核心玩法与机制

1. **贴身触觉与流体边界**
   - 仅渲染玩家身体碰撞箱周围（默认 `0.24` 格）直接接触的方块表面、手部高度附近（`0.70` 格）可摸到的台面、箱子等动态方块实体以及水流/岩浆流体边界。
   - 以低饱和度触觉着色呈现贴身空间感，同时保留玩家自身模型。

2. **空间听觉声呐与声源轮廓**
   - 实时捕获 `96` 格内的空间音效（同屏最多显示 `6` 个声源 + 自身脚步），与 OpenAL 声道时长同步绘制穿墙可见的彩色声纹波环与名称标签：
     - **红** (`#FF514C`)：敌对生物 · **橙** (`#FF9A3E`)：火焰/岩浆/爆炸等危险 · **青** (`#43DEED`)：水流/雨声 · **绿** (`#C3DF63`)：中立/友好生物 · **白**：自身脚步 · **淡紫**：其他环境音。
   - 当附近生物发声或行走时，还会在其位置短暂显现持续 `5 秒` 的彩色点云轮廓。

3. **盲杖 (`blind_perception:cane`) — LiDAR 点云地图**
   - **合成配方**：工作台竖排 `1×任意羊毛 + 2×木棍`（从上至下：`羊毛 / 木棍 / 木棍`）。
   - **使用方式**：站在实地上右键敲击，或手持于主手/副手时每 `1 秒 (20 tick)` 自动敲击一次（跳跃、坠落、游泳、飞行时不可敲击）。
   - **静态世界记忆**：从脚底上方发射 `4096` 条斐波那契球面射线（半径 `12` 格，分 `4 tick` 渐进采样以保持流畅），采样原版方块模型的真实像素色，以 `330ms` 扩散波浪在世界坐标中固定留存（上限 `32000` 个记忆片元，FIFO 淘汰；方块变动后再次扫到会自动刷新擦除；生物点云留存 `5 秒` 后淡出；死亡或跨维度自动清空）。

4. **眼罩 (`blind_perception:blindfold`) — 可逆暗夜模式**
   - **合成配方**：工作台横排 `线 + 任意羊毛 + 线`。
   - **使用方式**：右键穿戴到头部装备槽即进入暗夜感知，随时摘下立即恢复正常视野。

5. **持久暗夜模式（木棍封目）**
   - 在正常视野下，手持原版**木棍 (`minecraft:stick`)** 长按右键蓄力 **3 秒（`60 tick`）**，即可无声进入**持久暗夜模式**（生命值降至半颗心，且持久暗夜状态在死亡重生后依然保留，适合硬核暗夜生存挑战）。

6. **生存模式视力恢复**
   - 除摘下眼罩外，处于持久暗夜模式的玩家可通过以下任一原版生存方式恢复正常视野：
     1. 食用 **附魔金苹果 (`minecraft:enchanted_golden_apple`)**；
     2. 拥有 **夜视** 效果时食用 **金苹果 (`minecraft:golden_apple`)**；
     3. 拥有 **生命恢复** 效果时饮用 **夜视药水**，或食用 **金胡萝卜 (`minecraft:golden_carrot`)**。
   - 恢复时会播放清澈的信标音效与光粒特效。

### 指令

- `/blind cure [玩家]` — 恢复正常视野（对自己使用无需 OP，指定其他玩家需 OP 2 级）
- `/blind afflict [玩家]` — 进入持久暗夜模式
- `/blind status [玩家]` — 查看持久暗夜与当前感知状态

### 配置与第三方模组兼容

- 配置文件自动生成于 `config/blind-perception.json`（含 `22` 项客户端参数，可自由调整贴触半径、触觉饱和度、声源距离、声纹上限、盲杖扫描范围/射线数/记忆点数上限/亮度/片元尺寸，以及光影/HUD 兼容开关）。
- 内置可选兼容（仅在对应模组安装时自动生效，未安装时零开销）：
  - **Oculus / Iris**：暗夜状态下自动绕过光影最终合成以保持纯黑感知（仅在 **Oculus + VanillaPlus** 下实测，未测试其他光影加载器或其他光影包）。
  - **Jade / ToroHealth / EnhancedVisuals**：暗夜状态下自动屏蔽可能泄露视野的信息覆盖层。
  - **FirstPersonModel / Yes Steve Model (YSM 2 & 3)**：第一人称自身身体与自定义模型头部安全适配。

---

## English Overview

Inspired by ***Scanner Sombre***, **Echoes in the Dark** replaces conventional sight with tactile contact rendering, spatial acoustic sonar rings, and static LiDAR point-cloud memory.

### Key Features

- **Tactile Contact Surfaces & Fluid Boundaries**: Only block faces touching your hitbox (`0.24` blocks), nearby ledge tops within hand reach (`0.70` blocks), animated block entities (such as chests), and fluid boundaries are rendered, passed through a custom desaturation shader (`0.36` default).
- **Spatial Sound Sonar**: Captures spatial sounds up to `96` blocks away (up to `6` active visual rings + own footsteps), synchronized live to OpenAL channel playback with color-coded acoustic ripples, directional labels, and transient `5s` point-cloud outlines on noisy creatures.
- **White Cane (`blind_perception:cane`)**: Crafted vertically with `1× Wool + 2× Stick`. Right-click (or auto-tap every `1s` while grounded and held) to cast a `4096`-ray Fibonacci spherical LiDAR scan (`12`-block range, `32,000`-mark static FIFO memory) sampled directly from block textures.
- **Blindfold (`blind_perception:blindfold`)**: Crafted with `String + Wool + String`. Equip in the head slot for reversible dark perception; unequip anytime to restore sight.
- **Persistent Dark Mode**: Hold right-click on a vanilla `Stick` for `3` seconds (`60` ticks) to quietly enter persistent dark mode (survives death/respawn, lowers health to `1.0` HP) for dedicated dark-perception survival runs.
- **Survival Vision Recovery**: Recover from persistent dark mode in survival by:
  1. Eating an **Enchanted Golden Apple**;
  2. Eating a **Golden Apple** while under **Night Vision**;
  3. Drinking a **Potion of Night Vision** (or eating a **Golden Carrot**) while under **Regeneration**.
- **Commands**: `/blind cure [player]`, `/blind afflict [player]`, `/blind status [player]`.
- **Standalone & Compatible**: Zero required library mods on Forge `1.20.1` (`47+`); built-in optional compatibility for **Iris / Oculus**, **Jade**, **ToroHealth**, **EnhancedVisuals**, **FirstPersonModel**, and **Yes Steve Model (YSM 2 & 3)**. Configurable via `config/blind-perception.json`.

---

## Building from Source

```bash
./gradlew clean build
```

Output jar: `build/libs/echoes-in-the-dark-1.0.0.jar`.

---

## 免责声明与维护说明 / Disclaimer & Maintenance

- **Vibe Coding 说明**：本项目为 **Vibe Coding（AI 辅助编程）** 产物，作者本人编程能力相当有限。
- **光影测试范围**：仅在 **Oculus + VanillaPlus** 光影下实测，未测试其他光影加载器或其他光影包。
- **免责声明**：本作品按「现状（AS IS）」免费开源提供，安装或更新前请务必备份游戏存档；作者不对因版本冲突、模组组合或使用本作品造成的任何存档损坏或其他损失承担责任。
- **维护说明**：本项目为个人兴趣作品，**随缘维护**，不保证回复或修复所有 Issue，也不承诺跟进后续 Minecraft / Forge 版本迁移；欢迎在遵守 MIT 许可协议的前提下自行 Fork 修改或移植。

*Disclaimer & Maintenance: This project was built via **vibe coding** (AI-assisted development); the author's own programming skills are quite limited. Tested only with **Oculus + VanillaPlus** shaders — other shader loaders and shader packs are untested. Provided "AS IS" under the MIT License; maintained casually on a best-effort basis with no guarantee of future version ports.*
