# Navigation Boost for Microsoft Flight Simulator

> 通过 GNSS 信息在模拟器与移动设备之间的传递，实现更好的导航服务。

---

## 项目简介

Navigation Boost 将微软模拟飞行中飞机的实时 GNSS 数据（经纬度、高度、航向、速度等）通过局域网 UDP 传输至 Android 设备，注入为系统级虚拟 GPS 位置，从而让高德地图、Garmin Pilot 等第三方导航应用直接显示飞机的实时位置。

```
MSFS (SimConnect)  →  Python 脚本 (UDP/JSON)  →  Android 虚拟 GPS  →  第三方导航应用
```

### 解决什么问题？

- **航电学习门槛高**：机载航电导航系统复杂，部分低端航电和老旧飞机没有电子地图
- **航空地图地标匮乏**：航空电子地图对目视飞行（VFR）不友好，缺少河流、公路、城镇等地标参照物
- **没有可用的 EFB**：MSFS 2020 无内置 EFB，第三方插件昂贵；2024 内置 EFB 体验不佳
- **手动打航路点太麻烦**：懒是第一生产力

---

## 兼容性

| 项目 | 支持情况 | 测试情况 |
|------|---------|---------|
| Microsoft Flight Simulator 2024 | 理论支持 | 已测试，可用 |
| Microsoft Flight Simulator 2020 | 理论支持 | 未测试 |
| Android 8.0+（API 26+） | 支持 | 已测试 |
| iOS | **不支持** | — |
| 高德地图 | 理论支持 | 已测试，可用 |
| Garmin Pilot 及其他 GPS 应用 | 理论支持 | 未测试 |

> 手机端理论上支持所有读取 GPS 信息的 Android 应用，欢迎测试更多应用并反馈。

---

## 快速开始

### 准备工作

#### 1. 安装 Python

前往 [python.org](https://www.python.org/downloads/) 下载并安装 Python 3.8+。安装时勾选 **Add Python to PATH**。

#### 2. 安装 SimConnect 依赖

打开 CMD 或 PowerShell，执行：

```powershell
pip install SimConnect
```

> 该包无国内镜像，使用官方 PyPI 仓库安装。如遇网络问题，请检查网络连接或使用代理。依赖详情见 `requirements.txt`（`SimConnect>=0.4`）。

#### 3. 手机安装 APK

将 `install it on you Android device.apk` 传输至手机并安装。安装时需授予"安装未知来源应用"权限。

> 要求 Android 8.0（API 26）及以上系统。

#### 4. 编辑启动脚本

编辑 `start.bat`，将 `--host` 参数改为你手机的局域网 IP 地址：

```bat
python gnss_udp_sender.py --host 192.168.31.165 --port 29900
```

**如何查看手机 IP：**
- Android：设置 → WLAN → 点击已连接的 WiFi → 查看 IP 地址

> 确保 PC 与手机连接在 **同一局域网** 下。

#### 5. 运行启动脚本

双击 `start.bat` 运行。脚本会自动连接 SimConnect 并以 10 Hz 频率发送 GNSS 数据。

#### 6. 手机端配置与启动

1. 打开手机上安装的 Navigation Boost 应用
2. 进入 **设置 → 开发者选项 → 选择模拟位置应用**，选择本应用
3. 回到应用，确认监听端口为 `29900`（默认值，与 PC 端一致）
4. 打开开关启动服务
5. 状态栏显示"收到包数"递增、"模拟位置: 已注入"即表示连接成功

至此，打开高德地图等导航应用，即可看到模拟器中飞机的实时位置。

---

## 启动脚本说明

`start.bat` 的核心命令：

```bash
python gnss_udp_sender.py --host <手机IP> --port 29900
```

### 命令参数

| 参数 | 默认值 | 说明 |
|------|--------|------|
| `--host` | `127.0.0.1` | 目标设备的局域网 IP（使用手机 LAN IP） |
| `--port` | `29900` | UDP 目标端口 |
| `--rate` | `10` | 发送频率（Hz） |
| `--timeout` | `2000` | SimConnect 请求超时（毫秒） |

### 完整启动脚本示例

```bat
@echo off
python gnss_udp_sender.py --host 192.168.31.165 --port 29900
pause
```

---

## 数据协议

PC 端通过 UDP 发送 JSON 格式的 GNSS 数据包，默认频率 10 Hz：

```json
{
  "timestamp": 1721000000.123,
  "gps": {
    "latitude": 39.904200,
    "longitude": 116.407400,
    "altitude_m": 1200.0,
    "ground_speed_kmph": 250.2,
    "true_track_deg": 90.5,
    "mag_track_deg": 87.3,
    "vertical_speed_fps": 0.0,
    "utc_time_s": 45200.0,
    "magvar_deg": -3.2
  }
}
```

### 字段说明

| JSON 字段 | SimConnect 变量 | 单位 | 说明 |
|-----------|-----------------|------|------|
| `latitude` | GPS_POSITION_LAT | 度 | 纬度 |
| `longitude` | GPS_POSITION_LON | 度 | 经度 |
| `altitude_m` | GPS_POSITION_ALT | 米 | 海拔高度 |
| `ground_speed_kmph` | GPS_GROUND_SPEED | km/h | 地速（原始 m/s 已转换） |
| `true_track_deg` | GPS_GROUND_TRUE_TRACK | 度 | 真航迹角（原始弧度已转换） |
| `mag_track_deg` | GPS_GROUND_MAGNETIC_TRACK | 度 | 磁航迹角（原始弧度已转换） |
| `vertical_speed_fps` | GPS_VERTICAL_SPEED | ft/s | 垂直速度 |
| `utc_time_s` | GPS_UTC_TIME | 秒 | UTC 时间 |
| `magvar_deg` | GPS_MAGVAR | 度 | 磁差（原始弧度已转换） |

---

## 目录结构

```
MSFS/
├── gnss_udp_sender.py                    # PC 端：SimConnect 数据采集 + UDP 发送
├── start.bat                             # 启动脚本（需编辑 IP 地址）
├── requirements.txt                      # Python 依赖：SimConnect>=0.4
├── install it on you Android device.apk  # Android 端安装包
├── LICENSE                               # GPLv2
├── readme.md                             # 本文件
└── android-virtual-gps/                  # Android 端源码（Kotlin + Compose）
    └── app/
        ├── build.gradle.kts             # 构建配置
        └── src/main/
            ├── AndroidManifest.xml
            ├── java/com/msfsgnss/virtualgps/
            │   ├── MainActivity.kt       # 主界面（端口设置、开关、状态显示）
            │   ├── GpsService.kt         # 前台服务：UDP 监听 + 数据注入
            │   ├── GnssData.kt           # JSON 数据解析
            │   ├── MockLocationProvider.kt # Android 模拟位置注入
            │   └── GpsState.kt           # 全局状态管理
            └── res/                      # 资源文件
```

---

## 技术架构

### PC 端（`gnss_udp_sender.py`）

- 通过 `SimConnect` 库连接 MSFS，读取 9 个 GPS 相关 SimVar
- 自动单位转换：地速 m/s → km/h，航迹角/磁差 弧度 → 度
- 以 JSON 格式封装，通过 UDP 发送至目标设备
- 默认 10 Hz 发送频率，支持自动重连（最多 10 次重试，间隔 2 秒）
- 双击运行时窗口保持打开，便于查看日志

### Android 端（`android-virtual-gps`）

- **前台服务**（`GpsService`）：在指定端口监听 UDP 数据包，解析 JSON
- **模拟位置注入**（`MockLocationProvider`）：通过 Android `LocationManager.setTestProviderLocation()` 将 GNSS 数据写入系统 GPS 位置
- **Jetpack Compose UI**：实时显示端口配置、运行状态、收到的包数、最新位置信息
- 要求在开发者选项中将本应用设为"模拟位置应用"
- 最低支持 Android 8.0（API 26），目标 Android 14（API 34）

---

## 目标用户

- **VFR 新人**：不想学复杂航电操作，只想体验纯粹目视飞行乐趣
- **地标导航爱好者**：希望依靠河流、公路、城镇等地标导航
- **风景飞行家**：享受模拟飞行中壮丽景色
- **EFB 追求者**：觉得 2024 内置 EFB 不好用，或 2020 没有可用 EFB

---

## 常见问题

**Q: 启动脚本运行后提示连接失败？**
确保模拟飞行已启动并进入飞行状态。脚本会自动重试 10 次（间隔 2 秒），如果 MSFS 未运行则会超时退出。

**Q: 手机端"收到包数"始终为 0？**
- 检查 PC 与手机是否在同一局域网
- 检查 `start.bat` 中 `--host` IP 地址是否为手机的真实 IP
- 检查 PC 防火墙是否放行了 UDP 29900 端口

**Q: 手机显示"未授予模拟位置权限"？**
进入 **设置 → 开发者选项 → 选择模拟位置应用**，选择 Navigation Boost 应用。应用界面内有"打开开发者选项"快捷按钮。

**Q: 状态显示收到数据，但高德地图位置不更新？**
确认已开启模拟位置权限（状态显示"模拟位置: 已注入"），然后强制停止高德地图并重新打开。

**Q: 支持 MSFS 2020 吗？**
理论上支持，SimConnect 接口在 2020 和 2024 间兼容。但仅在 2024 上测试过，如遇问题欢迎反馈。

**Q: 支持 iOS 吗？**
不支持。iOS 系统不开放模拟位置 API，本方案仅适用于 Android。

**Q: 除了高德地图还能用什么？**
理论上所有读取 GPS 信息的 Android 应用都可以使用。包括但不限于 Garmin Pilot、Google Maps、Waze 等。欢迎测试更多应用。

---

## 从源码构建 Android 应用

如需自行编译 APK，使用 Android Studio 打开 `android-virtual-gps/` 目录：

- Gradle 版本：8.7 / 9.4.1
- Kotlin + Jetpack Compose（Material 3）
- compileSdk: 34, minSdk: 26, targetSdk: 34

构建 Debug APK：`./gradlew assembleDebug`，输出位于 `app/build/outputs/apk/debug/app-debug.apk`。

---

## 价值与意义

- **减少地面准备时间**：彻底摒弃手动打航路点的模式
- **减小导航出错概率**：飞行途中可使用更加直观的地图
- **低资源占用**：本地化运行，只有微小的性能开销，不影响模拟飞行帧率

---

## License

本项目基于 [GNU General Public License v2](LICENSE) 开源。

---

© 2026 Navigation Boost. 为模拟飞行社区而造。
