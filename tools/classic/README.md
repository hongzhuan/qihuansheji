# 奇幻射击 v1.5 长局稳定性修复版

这两种构建均从 v1.0 发布的原始 APK 出发，保留原始 classes.dex、Unity 启动入口、原生库和关卡资源。沿用 v1.2 的炸弹与宝箱修复，不包含 v1.3.1 的存档管理界面和迁移助手。目标 SDK 24，需兼容 32 位 ARM 游戏。独立包名允许两个版本与旧游戏共存，各自使用独立进度。

| 版本 | 包名 | 变化 |
| --- | --- | --- |
| 经典修复 | com.hongzhuan.qihuansheji.classic | 原有资源规则 |
| 无限资源 | com.hongzhuan.qihuansheji.unlimited | 可消费金币和累计击杀数各 9,999,999，奇幻币 999,999，普通和超级英雄碎片各 9,999。触屏使用已装备的主动道具不扣次数 |

无限版对新号初始化、正常奖励和消费时的普通金币与击杀余额进行补充，沿用原存档编码。奇幻币和碎片在显示和消费判定时使用固定余额，不将虚拟余额写入掉落逻辑。保留单局战绩、装备和解锁条件、掉落概率、道具冷却及付费流程。仅适用于本地游戏，不能代替真实付款。

## v1.5 的改动

两个 APK 的版本名分别为 `1.5.0-classic` 和 `1.5.0-unlimited`，版本号均为 150。同签名、同包名的 v1.4 用户可直接覆盖升级。生成时先验证原版和已有炸弹、宝箱补丁，再应用无限版专属的资源改动，最后在临时目录中处理两个版本共用的稳定性补丁。仓库中的 Unity 原始构建输入保持不变。

| 补丁 | 作用 |
| --- | --- |
| [lifetime.py](stability/lifetime.py) | 对照实测的 19 条 BulletData 记录，在缺少默认动画的情况下改用原有计时销毁流程。2000118 采用已有的 1 秒，其余 18 条参考 2000093、2000132 设为 3 秒。保留原有伤害、发射器和技能字段。 |
| [DefaultClip.cs](stability/DefaultClip.cs) | 检查默认动画片段是否有效，避免读取空片段的名称，仍初始化暂停状态和具名动画。 |
| [AnimationEvents.cs](stability/AnimationEvents.cs) | 同一动画片段按通道、动作名、回调名和帧去重。实际目标保存在各模型自己的列表中，继续由游戏检查归属并派发。 |
| [BulletReferences.cs](stability/BulletReferences.cs) | 只跟踪需要在松手时处理的射击，Unity 销毁弹体时从玩家和所属角色的列表中移除。 |
| [DropLabels.cs](stability/DropLabels.cs) | 拾取提示的透明度动画结束后释放本次提示。不会清理场上的宝箱，也不改变奖励。 |

## 重建和测试

在仓库根目录运行。准备 Python 3.9+、Android SDK 34、JDK 17、PowerShell 7.3+ 和 [v1.0 的原始 APK](https://github.com/hongzhuan/qihuansheji/releases/tag/v1.0)。从 Mono.Cecil 0.11.6 的 NuGet 包取出 `lib/netstandard2.0/Mono.Cecil.dll`。此依赖只在构建和测试时使用。使用一个尚未存放同名 APK 的输出目录。

~~~powershell
$bt = "$env:ANDROID_HOME/build-tools/34.0.0"
$platform = "$env:ANDROID_HOME/platforms/android-34/android.jar"
$cecil = "../Mono.Cecil.dll"
python -B tools/classic/build.py --base ../FantasyShooter-1.0-original.apk --aapt "$bt/aapt.exe" --platform $platform --cecil $cecil --out ../classic-output
~~~

对 classic.apk 和 unlimited.apk 依次做 zipalign 和 apksigner 签名。更新同包应用时复用相应密钥。密钥和口令均在仓库外保管。

以下测试在 Windows 上使用 PowerShell 7.3+ 及 .NET Framework 4.x 的 csc.exe。每次在独立进程中加载 APK 内的 .NET 代码，只对本地可信构建运行。文件对比需要另外下载 [v1.4 对应的已签名 APK](https://github.com/hongzhuan/qihuansheji/releases/tag/v1.4)。

~~~powershell
$tests = "tools/classic/stability/tests"
foreach ($variant in "classic","unlimited") {
    $apk = "../classic-output/$variant.apk"
    python -B "$tests/test-payload.py" --previous "../FantasyShooter-1.0.2-$variant.apk" --apk $apk --variant $variant
    pwsh -NoProfile -File tools/classic/test-wallet.ps1 -Apk $apk -Variant $variant
    pwsh -NoProfile -File "$tests/test-events.ps1" -Apk $apk
    pwsh -NoProfile -File "$tests/test-bullet-references.ps1" -Apk $apk
    pwsh -NoProfile -File "$tests/test-drop-labels.ps1" -Apk $apk -Cecil $cecil
}
~~~

主机测试覆盖武器购买、关卡解锁、1,000 轮收支、空动画初始化、暂停恢复、同类怪物的攻击事件分发、连续射击、松手与计时销毁、提示淡出。测试用替代实现模拟 Unity 原生调用和销毁时机。另需在设备上检查覆盖升级、角色解锁、持续武器松手、炸弹命中与落空、空中击杀后的宝箱拾取，以及长时间战斗。

## v1.5 模拟器对照记录

Android 6 ARM 模拟器，经典版独立诊断包。试炼之森、牧羊人山姆、自动射击、无敌保护、3 倍游戏时间，定期对敌人施加额外伤害以快速切换波次。诊断包与发布包分开构建。以下为各一次对局，从进入战斗后首次采样开始计时，随机刷怪和实际帧率有差异。

| 观测项 | v1.4 | v1.5 |
| --- | ---: | ---: |
| 游戏内时间 | 22 分 22 秒 | 25 分 27 秒 |
| 波次回绕次数 | 2 | 3 |
| 怪物死亡次数 | 2,785 | 3,299 |
| 10 个动画片段累计注册事件 | 133 | 11 |
| 单片段累计注册峰值 | 29 | 2 |
| 空目标或归属错误的回调 | 1,689 | 0 |
| 玩家列表中失效的子弹引用峰值 | 799 | 0 |
| 场景内 DropLabel 名称对象采样峰值 | 19 | 2 |

在无限资源版独立诊断包中调用游戏的 `ManagerBullet.Create`，分别生成 19 种异常弹体和对照弹体 2000093、2000132。最后一次生成后第 7 个游戏秒检查时，21 个对象均已消失。另行生成的 2000617 按计时回收，2000009 保留至松手，所属角色列表最终清空。5 个同时创建的拾取提示也在淡出后回收。

在同一模拟器上用两个正式签名包分别覆盖 v1.4，两个应用的安装身份不变，升级前和升级后首次启动前的 6 份 SharedPreferences 文件 SHA-256 一致。

新旧两次长局测试都没有发生进程退出。这些数据验证了对象回收和事件派发方面的改进。尚未取得玩家设备的崩溃堆栈，无法判定历史闪退的全部原因。启动时仍可能记录原有的广告配置解析错误，本版未改动广告接口。
