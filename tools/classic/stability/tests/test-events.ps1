# Execute the APK's actual MyAnimation and AnimEvent IL on Windows.
# Only run on a trusted local build. The native Unity-facing calls use stubs.
param(
    [Parameter(Mandatory)][string]$Apk,
    [string]$Compiler = "$env:SystemRoot/Microsoft.NET/Framework64/v4.0.30319/csc.exe"
)
$ErrorActionPreference = 'Stop'
$apkPath = (Resolve-Path -LiteralPath $Apk).Path
$temp = [IO.Directory]::CreateTempSubdirectory('qh-events-').FullName
try {
    $archive = [IO.Compression.ZipFile]::OpenRead($apkPath)
    try {
        foreach ($lib in 'Assembly-UnityScript.dll','UnityScript.Lang.dll','Boo.Lang.dll') {
            $entry = $archive.GetEntry("assets/bin/Data/Managed/$lib")
            [IO.Compression.ZipFileExtensions]::ExtractToFile($entry, "$temp/$lib")
        }
    } finally {
        $archive.Dispose()
    }
    & $Compiler /nologo /target:library "/out:$temp\UnityEngine.dll" "$PSScriptRoot\AnimationStubs.cs"
    if ($LASTEXITCODE) { throw 'Unable to compile animation test doubles' }
    & $Compiler /nologo "/r:$temp\UnityEngine.dll" "/r:$temp\Assembly-UnityScript.dll" `
        "/r:$temp\UnityScript.Lang.dll" "/r:$temp\Boo.Lang.dll" "/out:$temp\Events.exe" "$PSScriptRoot\Events.cs"
    if ($LASTEXITCODE) { throw 'Unable to compile event tests' }
    & "$temp/Events.exe"
    if ($LASTEXITCODE) { throw 'Event tests failed' }
} finally {
    foreach ($file in 'Events.exe','UnityEngine.dll','Assembly-UnityScript.dll','UnityScript.Lang.dll','Boo.Lang.dll') {
        [IO.File]::Delete((Join-Path $temp $file))
    }
    [IO.Directory]::Delete($temp)
}
