param(
    [Parameter(Mandatory)][string]$Cecil,
    [Parameter(Mandatory)][string]$Work
)
$ErrorActionPreference = 'Stop'
$cecilPath = (Resolve-Path -LiteralPath $Cecil).Path
$workPath = (Resolve-Path -LiteralPath $Work).Path
Add-Type -Path $cecilPath
$sources = 'DefaultClip','BulletReferences','AnimationEvents','DropLabels' |
    ForEach-Object { Join-Path $PSScriptRoot "$_.cs" }
Add-Type -Path $sources -ReferencedAssemblies $cecilPath,'System.Linq','System.Collections','System.Runtime','netstandard'

$resolver = [Mono.Cecil.DefaultAssemblyResolver]::new()
$resolver.AddSearchDirectory($workPath)
$resolver.AddSearchDirectory((Resolve-Path "$PSScriptRoot/../../../assets/bin/Data/Managed").Path)
$options = [Mono.Cecil.ReaderParameters]::new()
$options.AssemblyResolver = $resolver
$output = New-Item -ItemType Directory -Path "$workPath/patched"
try {
    foreach ($name in 'Assembly-UnityScript.dll','Assembly-CSharp.dll') {
        $module = [Mono.Cecil.ModuleDefinition]::ReadModule("$workPath/$name", $options)
        try {
            $refs = $module.AssemblyReferences.FullName
            if ($name -eq 'Assembly-UnityScript.dll') {
                [DefaultClip]::Apply($module)
                [BulletReferences]::Apply($module)
                [AnimationEvents]::Apply($module)
            } else {
                [DropLabels]::Apply($module)
            }
            if (Compare-Object $refs $module.AssemblyReferences.FullName) {
                throw "Unexpected runtime dependency in $name"
            }
            $module.Write((Join-Path $output.FullName $name))
        } finally {
            $module.Dispose()
        }
    }
} finally {
    $resolver.Dispose()
}
