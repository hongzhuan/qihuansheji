# qihuansheji
奇幻射击的反编译并尝试bug修复

## [奇幻射击 v1.5 长局稳定性修复版](https://github.com/hongzhuan/qihuansheji/releases/tag/v1.5)

| 下载 | 资源规则 |
| --- | --- |
| [经典修复版 APK](https://github.com/hongzhuan/qihuansheji/releases/download/v1.5/FantasyShooter-1.5.0-classic.apk) | 保留原有金币、击杀数、道具和角色成长规则 |
| [无限资源版 APK](https://github.com/hongzhuan/qihuansheji/releases/download/v1.5/FantasyShooter-1.5.0-unlimited.apk) | 沿用 v1.4 的金币、累计击杀、奇幻币、两种英雄碎片和已装备主动道具规则 |

**从 v1.4 升级时，选择原来使用的版本直接覆盖安装，请勿先卸载。** 两版延续各自的包名和相同的项目测试签名，Android 版本号升至 150。经典版和无限资源版可以共存，进度各自独立。手机需要支持 32 位 ARM 应用。

两版保留炸弹、宝箱修复和原版启动流程。此次修复了 19 种弹体在默认动画缺失时无法回收的问题，避免同类怪物重复注册动画事件，及时清理失效子弹引用，并在拾取提示淡出后释放文字对象。原先偶发的闪退尚未取得崩溃堆栈，不能确认所有闪退都由这些问题引起。

从原版、v1.2 或 v1.3.1 安装本版会使用独立存档。请保留原应用。需要手机存档迁移及导入导出的玩家可继续使用 [v1.3.1](https://github.com/hongzhuan/qihuansheji/releases/tag/v1.3.1)。

[补丁源码、构建步骤和回归测试](tools/classic/README.md)

## [奇幻射击 v1.4 经典修复版与无限资源版](https://github.com/hongzhuan/qihuansheji/releases/tag/v1.4)

两个版本都基于原版 1.0.2，启动后直接进入游戏。炸弹落空后不再造成残留伤害，直接命中仍会扣血。怪物在空中被击败时，掉落的宝箱会落在地面。

| 下载 | 适合的玩法 |
| --- | --- |
| [经典修复版 APK](https://github.com/hongzhuan/qihuansheji/releases/download/v1.4/FantasyShooter-1.0.2-classic.apk) | 保留原有金币、击杀数、道具和角色成长规则 |
| [无限资源版 APK](https://github.com/hongzhuan/qihuansheji/releases/download/v1.4/FantasyShooter-1.0.2-unlimited.apk) | 可反复消费金币、累计击杀数、奇幻币和两种英雄碎片，触屏使用已装备的主动道具不扣次数 |

无限资源版的金币和累计击杀数各为 9,999,999，奇幻币为 999,999，两种英雄碎片各为 9,999。角色仍需手动解锁，单局击杀照常统计。

**安装前请保留旧游戏。** 两个包使用不同的应用 ID，可与原版、v1.2 或 v1.3.1 共存，各自从新存档开始。它们不包含存档迁移和导入导出功能。需要存档管理的玩家可继续使用 [v1.3.1](https://github.com/hongzhuan/qihuansheji/releases/tag/v1.3.1)。

v1.4 是本次发布标签，APK 版本名沿用 1.0.2 并带有 classic 或 unlimited 后缀。两个 APK 均使用项目测试签名，需要手机支持 32 位 ARM 应用。

[查看两个版本的源码、构建步骤和验证脚本](https://github.com/hongzhuan/qihuansheji/tree/v1.4/tools/classic)

## [1.3.1 存档迁移版下载](https://github.com/hongzhuan/qihuansheji/releases/tag/v1.3.1)

新玩家只需安装 FantasyShooter-1.3.1.apk。首次从原版或 1.2 迁移时另装 FantasyShooter-Migration-1.0.apk，需要 Android 11 以上（含 11）及 Shizuku 无线调试。日常导入导出无需助手。游戏需要 32 位 ARM 运行支持。

[手机迁移、备份与恢复说明](tools/save/README.md)。修复版使用独立应用 ID `com.hongzhuan.qihuansheji`，版本号 131。迁移助手沿用检测版应用 ID，版本号 2。请勿卸载旧游戏。

在仓库根目录使用 JDK 17、Python 3、Android SDK 34 构建。准备 1.0 发布附件和 Maven Central 的 dev.rikka.shizuku 13.1.5 四个 AAR，分别放入 ../aars 下并命名为 api.aar、aidl.aar、provider.aar、shared.aar。

~~~powershell
$bt = "$env:ANDROID_HOME/build-tools/34.0.0"
$platform = "$env:ANDROID_HOME/platforms/android-34/android.jar"
python tools/save/build.py --base ../FantasyShooter-1.0-original.apk --platform $platform --build-tools $bt --aars ../aars --out ../unsigned
~~~

对输出的 game.apk 和 assistant.apk 先 zipalign 再使用同一密钥签名。不要提交签名材料。自用签名需要调整 Main.java 的证书指纹。tools/build_coexist.py 仅构建中间包，缺少存档启动页，不可独立发布。

用真实新号导出的文件运行本地故障测试，使用临时目录作为输出目录。

~~~powershell
javac -encoding UTF-8 -cp $platform -d ../tests tools/save/Save.java tools/save/Snapshots.java tools/save/RecoveryTest.java
java -cp "../tests;$platform" com.hongzhuan.qihuansheji.probe.RecoveryTest ../example.qhsave
~~~

## 1.0 与 1.2 历史版本

- [1.0 原版](https://github.com/hongzhuan/qihuansheji/releases/tag/v1.0) 保留原始 APK 和签名。
- [1.2 修复版](https://github.com/hongzhuan/qihuansheji/releases/tag/v1.2) 修复炸弹消失后仍能造成伤害、怪物在空中死亡时宝箱悬空的问题。优先试用 SDK 24 包，SDK 18 包保留原版的目标 SDK。

两个版本沿用原游戏的 Android 版本号 1.0.2（102），均需要 32 位 ARM 运行支持。修复版使用独立测试签名，无法直接覆盖原签名版本。卸载前请先备份存档。

## 修复与验证

仓库包含反编译文件和 Unity 游戏资源。1.2 已包含修复后的文件。在仓库根目录运行以下命令即可校验，脚本仅依赖 Python 3 标准库。

~~~sh
python tools/bomb_fix.py
python tools/chest_fix.py
~~~

- bomb_fix.py 将普通炸弹和弹跳炸弹的扣血判定移到弹体直接命中时，保留爆炸表现。修改的是 BulletData 中的 9 条配置。
- chest_fix.py 在 Assembly-CSharp.dll 的 NPCDropManager.Drop 入口将传入坐标副本的 Y 设为 0，保留水平坐标、边界修正和奖励计数。

如需重放补丁，可在 1.2 工作副本中将上述两个资源恢复为 1.0 对应文件，再分别运行脚本并加上 --apply。脚本会校验原文件的 SHA-256。

## 1.2 打包说明

当前 smali 目录存放的是反编译的 Java 文件。直接用 Apktool 重建会缺少可用的启动代码。发布包以 1.0 的原始 APK 为基础，保留 classes.dex 和原生库，替换以下两个文件。

- assets/bin/Data/792a9a393c08e436dbe0e3a0432fe5bc
- assets/bin/Data/Managed/Assembly-CSharp.dll

SDK 24 版还将 AndroidManifest.xml 中的 targetSdkVersion 从 18 调整到 24。重新打包时需去除旧签名，使用 zipalign 对齐后再用 apksigner 签名和验证。
