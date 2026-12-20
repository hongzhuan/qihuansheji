# Run each trusted APK in a fresh PowerShell 7 process. This executes the
# game's patched managed methods. Unity's deferred OnDestroy is simulated.
param([Parameter(Mandatory)][string]$Apk)
$ErrorActionPreference = 'Stop'
$archive = [IO.Compression.ZipFile]::OpenRead((Resolve-Path -LiteralPath $Apk).Path)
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

Add-Type -TypeDefinition @'
using System;
using System.Collections;
using System.Reflection;
using System.Runtime.CompilerServices;

public static class BulletReferenceTest
{
    public static void Run(Assembly game)
    {
        const BindingFlags flags = BindingFlags.Instance | BindingFlags.Static |
                                   BindingFlags.Public | BindingFlags.NonPublic;
        var shot = game.GetType("BulletAI", true);
        var info = game.GetType("BULLETINFO", true);
        var track = shot.GetMethod("TrackJoystickBullet", flags);
        var attach = shot.GetMethod("TrackOwnerBullet", flags);
        var destroy = shot.GetMethod("OnDestroy", flags);
        var directField = shot.GetField("qhJoystickList", flags);
        var ownerField = shot.GetField("qhOwnerList", flags);
        var direct = (IList)Activator.CreateInstance(directField.FieldType);
        var owner = (IList)Activator.CreateInstance(ownerField.FieldType);
        var player = game.GetType("PlayerAI", true);
        // Check that the runtime can compile all four modified registration
        // paths. Their native Transform and Input calls require the simulator.
        foreach (var method in new[] { shot.GetMethod("Init", flags),
                 player.GetMethod("Fire", flags), player.GetMethod("UseItem", flags),
                 player.GetMethod("ReleaseJoystick", flags) })
            RuntimeHelpers.PrepareMethod(method.MethodHandle);

        object Fire(int[] conditions, bool hasOwner = false, bool fromPlayer = true)
        {
            var bullet = RuntimeHelpers.GetUninitializedObject(shot);
            var config = RuntimeHelpers.GetUninitializedObject(info);
            info.GetField("disappear", flags).SetValue(config, conditions);
            shot.GetField("info", flags).SetValue(bullet, config);
            if (hasOwner) attach.Invoke(null, new[] { owner, bullet });
            if (fromPlayer) track.Invoke(null, new[] { direct, bullet });
            return bullet;
        }

        void Drop(object bullet)
        {
            destroy.Invoke(bullet, null);
            if (directField.GetValue(bullet) != null || ownerField.GetValue(bullet) != null)
                throw new Exception("Destroyed bullet still references a list");
        }

        void Check(IList actual, params object[] expected)
        {
            if (actual.Count != expected.Length)
                throw new Exception($"Expected {expected.Length} bullets, found {actual.Count}");
            for (int i = 0; i < actual.Count; i++)
                if (!ReferenceEquals(actual[i], expected[i]))
                    throw new Exception($"Wrong bullet at index {i}");
        }

        track.Invoke(null, new object[] { direct, null });
        for (int i = 0; i < 50000; i++) Fire(new[] { 1, 4 });
        Check(direct);
        var beam = Fire(new[] { 5 }, true);
        var timed = Fire(new[] { 4, 5 }, true);
        var child = Fire(new[] { 5 }, true, false);
        var independent = Fire(new[] { 5 });
        Check(direct, beam, timed, independent);
        Check(owner, beam, timed, child);
        Drop(timed);
        Drop(timed);
        Check(direct, beam, independent);
        Check(owner, beam, child);
        owner.Clear(); // owner died before the end-of-frame callbacks
        Drop(child);
        Drop(independent);
        Check(owner);
        Check(direct, beam);
        Drop(beam);
        Check(direct);
        for (int i = 0; i < 20000; i++) Drop(Fire(new[] { 1, 4, 5 }, true));
        Check(direct);
        Check(owner);
    }
}
'@
[BulletReferenceTest]::Run($assembly)
Write-Output "PASS $Apk (50000 standard shots, mixed ownership and order, 20000 timed releases)"
