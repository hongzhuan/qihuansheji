# Run once per flavor in a fresh PowerShell 7 process with a trusted local APK.
param(
    [Parameter(Mandatory)][string]$Apk,
    [Parameter(Mandatory)][ValidateSet('classic','unlimited')][string]$Variant
)
$ErrorActionPreference = 'Stop'
$apkPath = (Resolve-Path -LiteralPath $Apk).Path
$archive = [IO.Compression.ZipFile]::OpenRead($apkPath)
try {
    foreach ($name in 'UnityEngine','Boo.Lang','UnityScript.Lang','Assembly-CSharp','Assembly-UnityScript') {
        $entry = $archive.GetEntry("assets/bin/Data/Managed/$name.dll")
        $stream = $entry.Open()
        $memory = [IO.MemoryStream]::new()
        try {
            $stream.CopyTo($memory)
            $memory.Position = 0
            $assembly = [Runtime.Loader.AssemblyLoadContext]::Default.LoadFromStream($memory)
        } finally {
            $stream.Dispose()
            $memory.Dispose()
        }
    }
} finally {
    $archive.Dispose()
}
$save = $assembly.GetType('SAVEDATA', $true)
$player = $save::data
$player.Show_me_gold(80000)
$save::showMeKill(50000)
$player.BuyWeapon(123,700)
if (-not $player.HasWeapon(123)) { throw 'Weapon not delivered' }
$save::UnLockStage([int[]](1,2), [int[]](300,400), 500)
if (-not $save::HasStage(500)) { throw 'Stage not unlocked' }
foreach ($i in 1..1000) {
    $player.Show_me_gold(-5)
    $player.Show_me_Iapgold(-7)
    $save::showMeIapKill(-10)
    $player.Show_me_gold(1)
    $save::showMeKill(1)
    $gold = $player.AllGold()
    $kills = $save::getKill()
    if ($Variant -eq 'classic') {
        if ($gold -ne (78900 - 11*$i) -or $kills -ne (49700 - 9*$i)) { throw "Classic round $i" }
    } elseif ($gold -ne 9999999 -or $kills -ne 9999999) {
        throw "Unlimited round $i"
    }
}
"PASS $Variant weapon purchase, stage unlock, 1000 rounds, gold=$gold kills=$kills"
