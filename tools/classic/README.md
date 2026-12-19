# 奇幻射击 1.0.2 经典分支

这两种构建均从 v1.0 发布的原始 APK 出发，保留原始 classes.dex、Unity 启动入口、原生库和关卡资源。沿用 v1.2 的炸弹与宝箱修复，不包含 v1.3.1 的存档管理界面和迁移助手。目标 SDK 24，需兼容 32 位 ARM 游戏。独立包名允许两个版本与旧游戏共存，各自使用独立进度。

| 版本 | 包名 | 变化 |
| --- | --- | --- |
| 经典修复 | com.hongzhuan.qihuansheji.classic | 原有资源规则 |
| 无限资源 | com.hongzhuan.qihuansheji.unlimited | 可消费金币和累计击杀数各 9,999,999，奇幻币 999,999，普通和超级英雄碎片各 9,999。触屏使用已装备的主动道具不扣次数 |

无限版对新号初始化、正常奖励和消费时的普通金币与击杀余额进行补充，沿用原存档编码。奇幻币和碎片在显示和消费判定时使用固定余额，不将虚拟余额写入掉落逻辑。保留单局战绩、装备和解锁条件、掉落概率、道具冷却及付费流程。仅适用于本地游戏，不能代替真实付款。

## 重建和测试

在仓库根目录准备 Python 3、Android SDK 34、JDK 17 及仓库 v1.0 的原始 APK。使用一个尚未存放同名 APK 的输出目录。

~~~powershell
$bt = "$env:ANDROID_HOME/build-tools/34.0.0"
$platform = "$env:ANDROID_HOME/platforms/android-34/android.jar"
python -B tools/classic/build.py --base ../FantasyShooter-1.0-original.apk --aapt "$bt/aapt.exe" --platform $platform --out ../classic-output
~~~

对 classic.apk 和 unlimited.apk 依次做 zipalign 和 apksigner 签名。更新同包应用时复用相应密钥。密钥和口令均在仓库外保管。

以下 PowerShell 7 测试会在本机加载 APK 内的 .NET 代码，只对本地可信构建运行。两版分别启动独立进程。

~~~powershell
pwsh -NoProfile -File tools/classic/test-wallet.ps1 -Apk ../classic-output/classic.apk -Variant classic
pwsh -NoProfile -File tools/classic/test-wallet.ps1 -Apk ../classic-output/unlimited.apk -Variant unlimited
~~~

检查武器购买、关卡解锁、连续 1,000 次收支后的金币和累计击杀数。另在设备上对照测试角色解锁、转盘、道具使用、炸弹直接命中和落空、空中击杀后的宝箱拾取。
