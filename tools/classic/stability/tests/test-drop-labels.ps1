# Run in a fresh PowerShell 7 process on a trusted local build only.
# Exercise the APK's real NGUI callback dispatch with engine calls stubbed in memory.
param(
    [Parameter(Mandatory)][string]$Cecil,
    [Parameter(Mandatory)][string]$Apk
)
$ErrorActionPreference = 'Stop'
Add-Type -Path (Resolve-Path -LiteralPath $Cecil).Path
$context = [Runtime.Loader.AssemblyLoadContext]::Default
$zip = [IO.Compression.ZipFile]::OpenRead((Resolve-Path -LiteralPath $Apk).Path)
try {
    foreach ($name in 'UnityEngine','Boo.Lang','UnityScript.Lang','Assembly-CSharp') {
        $entry = $zip.GetEntry("assets/bin/Data/Managed/$name.dll").Open()
        $memory = [IO.MemoryStream]::new()
        try {
            $entry.CopyTo($memory)
            $memory.Position = 0
            if ($name -eq 'Assembly-CSharp') {
                $module = [Mono.Cecil.ModuleDefinition]::ReadModule($memory)
                break
            }
            $null = $context.LoadFromStream($memory)
        } finally {
            $entry.Dispose()
            if ($name -ne 'Assembly-CSharp') { $memory.Dispose() }
        }
    }
} finally { $zip.Dispose() }

$ui = $module.GetType('UIManager')
$label = $ui.Methods | Where-Object Name -eq 'SetDropText'
$hook = $label.Body.Instructions
$release = ($ui.Methods | Where-Object Name -eq 'ReleaseDropLabel').Body.Instructions
if ($hook[-9].OpCode.Name -ne 'ldloc.1' -or $hook[-8].Operand.GenericArguments[0].FullName -ne 'TweenAlpha' -or
    $hook[-7].Operand.Name -ne 'onFinished' -or $hook[-3].OpCode.Name -ne 'ldc.i4.1' -or
    $release[0].Operand.Name -ne 'current' -or $release[1].Operand.Name -ne 'get_gameObject' -or
    $release[2].Operand.FullName -ne 'System.Void UnityEngine.Object::Destroy(UnityEngine.Object)') {
    throw 'Unexpected DropLabel registration or cleanup'
}

# Pass in the fade component directly instead of instantiating a scene object.
$op = [Mono.Cecil.Cil.OpCodes]
$label.Parameters[0].ParameterType = $module.GetType('TweenAlpha')
while ($hook.Count -gt 7) { $hook.RemoveAt(0) }
$hook.Insert(0, [Mono.Cecil.Cil.Instruction]::Create($op::Ldarg_1))

# Record the target instead of invoking get_gameObject and native Destroy.
$flags = [Mono.Cecil.FieldAttributes]::Public -bor [Mono.Cecil.FieldAttributes]::Static
$target = [Mono.Cecil.FieldDefinition]::new('Target', $flags, $module.GetType('UITweener'))
$ui.Fields.Add($target)
$release.RemoveAt(2)
$release[1].OpCode = $op::Stsfld
$release[1].Operand = $target

# No native Unity object is involved in the static callback's null test.
$setter = $module.GetType('EventDelegate').Methods | Where-Object { $_.Name -eq 'Set' -and $_.Parameters.Count -eq 1 }
$equal = $setter.Body.Instructions | Where-Object { $_.Operand.Name -eq 'op_Equality' }
$equal.OpCode = $op::Ceq
$equal.Operand = $null
$output = [IO.MemoryStream]::new()
try {
    $module.Write($output)
    $output.Position = 0
    $cs = $context.LoadFromStream($output)
} finally {
    $output.Dispose()
    $module.Dispose()
    $memory.Dispose()
}

$fade = $cs.GetType('TweenAlpha')
$current = $fade.GetField('current', 'Public,Static,FlattenHierarchy')
$finish = $fade.GetField('onFinished')
$manager = $cs.GetType('UIManager')
$instance = [Runtime.CompilerServices.RuntimeHelpers]::GetUninitializedObject($manager)
$observed = $manager.GetField('Target')
$execute = $cs.GetType('EventDelegate').GetMethods() | Where-Object { $_.Name -eq 'Execute' -and $_.IsStatic }
$set = $manager.GetMethod('SetDropText')

# Register several concurrent labels. Finish them in reverse order.
$clones = foreach ($index in 1..1000) {
    $clone = [Runtime.CompilerServices.RuntimeHelpers]::GetUninitializedObject($fade)
    $callbacks = [Activator]::CreateInstance($finish.FieldType)
    $finish.SetValue($clone, $callbacks)
    $null = $set.Invoke($instance, (,$clone))
    if ($callbacks.Count -ne 1 -or $null -ne $observed.GetValue($null)) { throw 'Invalid or premature cleanup' }
    $clone
}
if ($clones.Count -ne 1000) { throw "Unexpected clone count" }
[Array]::Reverse($clones)
foreach ($clone in $clones) {
    $callbacks = $finish.GetValue($clone)
    $current.SetValue($null, $clone)
    $execute.Invoke($null, (,$callbacks))
    if ($callbacks.Count -ne 0 -or ![Object]::ReferenceEquals($clone, $observed.GetValue($null))) {
        throw 'Wrong label or cleanup callback retained'
    }
}
"Passed 1,000 one-shot DropLabel callbacks in $Apk"
