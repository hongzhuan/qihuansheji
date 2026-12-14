# qihuansheji
奇幻射击的反编译并尝试bug修复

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
