using System;
using System.Linq;
using Mono.Cecil;
using Mono.Cecil.Cil;

// These two lists have different semantics. PlayerAI sends ReleaseJoystick
// only to direct shots. BaseAI also tracks emitter children for owner death.
public static class BulletReferences
{
    public static void Apply(ModuleDefinition module)
    {
        var shot = module.GetType("BulletAI");
        var player = module.GetType("PlayerAI");
        var list = player.Fields.Single(f => f.Name == "list_bullet").FieldType;
        var release = player.Methods.Single(m => m.Name == "ReleaseJoystick");
        var remove = MakeRemove(shot, list, release);
        var destroy = new MethodDefinition("OnDestroy", MethodAttributes.Private, module.TypeSystem.Void);
        if (shot.Methods.Any(m => m.Name == destroy.Name))
            throw new InvalidOperationException("BulletAI already has OnDestroy");
        shot.Methods.Add(destroy);

        var direct = MakeTrack(shot, list, "Joystick", remove, destroy, true);
        var owner = MakeTrack(shot, list, "Owner", remove, destroy, false);
        destroy.Body.GetILProcessor().Emit(OpCodes.Ret);
        Redirect(player, "Fire", direct, 1);
        Redirect(player, "UseItem", direct, 3);
        Redirect(shot, "Init", owner, 1);
    }

    static void Redirect(TypeDefinition type, string name, MethodDefinition helper, int count)
    {
        var method = type.Methods.Single(m => m.Name == name);
        var list = helper.Parameters[0].ParameterType;
        var sites = method.Body.Instructions.Where(i => i.OpCode == OpCodes.Callvirt &&
            i.Operand is MethodReference add && add.Name == "Add" &&
            add.DeclaringType.FullName == list.FullName).ToArray();
        if (sites.Length != count)
            throw new InvalidOperationException("Unexpected bullet registrations in " + method.FullName);
        foreach (var site in sites)
        {
            site.OpCode = OpCodes.Call;
            site.Operand = helper;
        }
    }

    static MethodDefinition MakeTrack(TypeDefinition shot, TypeReference list, string kind,
                                      MethodDefinition remove, MethodDefinition destroy, bool filter)
    {
        var field = new FieldDefinition("qh" + kind + "List", FieldAttributes.Private, list);
        shot.Fields.Add(field);
        var track = new MethodDefinition("Track" + kind + "Bullet",
            MethodAttributes.Assembly | MethodAttributes.Static, shot.Module.TypeSystem.Void);
        track.Parameters.Add(new ParameterDefinition(list));
        track.Parameters.Add(new ParameterDefinition(shot));
        shot.Methods.Add(track);
        var il = track.Body.GetILProcessor();
        var done = Instruction.Create(OpCodes.Ret);
        if (filter)
        {
            // The only consumer, BulletAI.ReleaseJoystick, does nothing unless
            // IsDisappearTime(5). The configuration is fixed during Init.
            var release = shot.Methods.Single(m => m.Name == "ReleaseJoystick");
            var check = release.Body.Instructions.Single(i =>
                i.Operand is MethodReference m && m.Name == "IsDisappearTime");
            if (check.Previous.OpCode != OpCodes.Ldc_I4_5)
                throw new InvalidOperationException("Unexpected joystick release condition");
            il.Emit(OpCodes.Ldarg_1);
            il.Emit(OpCodes.Brfalse, done);
            il.Emit(OpCodes.Ldarg_1);
            il.Emit(OpCodes.Ldfld, shot.Fields.Single(f => f.Name == "info"));
            il.Emit(OpCodes.Ldc_I4_5);
            il.Emit(OpCodes.Callvirt, (MethodReference)check.Operand);
            il.Emit(OpCodes.Brfalse, done);
        }
        // BaseAI's registration site already checks condition 5 and the owner.
        var add = shot.Methods.Single(m => m.Name == "Init").Body.Instructions
            .Select(i => i.Operand).OfType<MethodReference>()
            .Single(m => m.Name == "Add" && m.DeclaringType.FullName == list.FullName);
        il.Emit(OpCodes.Ldarg_0);
        il.Emit(OpCodes.Ldarg_1);
        il.Emit(OpCodes.Callvirt, add);
        il.Emit(OpCodes.Ldarg_1);
        il.Emit(OpCodes.Ldarg_0);
        il.Emit(OpCodes.Stfld, field);
        il.Append(done);

        // Destroy is deferred by Unity. Removing inside GoDie or DeleteObj
        // would skip the next shot in the owner's forward iteration. OnDestroy
        // also covers destruction by fade-out and parent scene teardown.
        var cleanup = destroy.Body.GetILProcessor();
        var next = Instruction.Create(OpCodes.Nop);
        cleanup.Emit(OpCodes.Ldarg_0);
        cleanup.Emit(OpCodes.Ldfld, field);
        cleanup.Emit(OpCodes.Brfalse, next);
        cleanup.Emit(OpCodes.Ldarg_0);
        cleanup.Emit(OpCodes.Ldarg_0);
        cleanup.Emit(OpCodes.Ldfld, field);
        cleanup.Emit(OpCodes.Call, remove);
        cleanup.Emit(OpCodes.Ldarg_0);
        cleanup.Emit(OpCodes.Ldnull);
        cleanup.Emit(OpCodes.Stfld, field);
        cleanup.Append(next);
        return track;
    }

    // Compare managed references directly. Unity's equality can treat a
    // destroyed component like null. The owner may also have cleared the list.
    static MethodDefinition MakeRemove(TypeDefinition shot, TypeReference list, MethodDefinition release)
    {
        var calls = release.Body.Instructions.Select(i => i.Operand).OfType<MethodReference>()
            .Where(m => m.DeclaringType.FullName == list.FullName).ToArray();
        var remove = new MethodDefinition("UntrackBullet", MethodAttributes.Private,
                                          shot.Module.TypeSystem.Void);
        remove.Parameters.Add(new ParameterDefinition(list));
        shot.Methods.Add(remove);
        remove.Body.Variables.Add(new VariableDefinition(shot.Module.TypeSystem.Int32));
        var il = remove.Body.GetILProcessor();
        var loop = Instruction.Create(OpCodes.Ldloc_0);
        var done = Instruction.Create(OpCodes.Ret);
        il.Emit(OpCodes.Ldarg_1);
        il.Emit(OpCodes.Callvirt, calls.Single(m => m.Name == "get_Count"));
        il.Emit(OpCodes.Stloc_0);
        il.Append(loop);
        il.Emit(OpCodes.Brfalse, done);
        il.Emit(OpCodes.Ldloc_0);
        il.Emit(OpCodes.Ldc_I4_1);
        il.Emit(OpCodes.Sub);
        il.Emit(OpCodes.Stloc_0);
        il.Emit(OpCodes.Ldarg_1);
        il.Emit(OpCodes.Ldloc_0);
        il.Emit(OpCodes.Callvirt, calls.First(m => m.Name == "get_Item"));
        il.Emit(OpCodes.Ldarg_0);
        il.Emit(OpCodes.Bne_Un, loop);
        il.Emit(OpCodes.Ldarg_1);
        il.Emit(OpCodes.Ldloc_0);
        il.Emit(OpCodes.Callvirt, calls.Single(m => m.Name == "RemoveAt"));
        il.Append(done);
        return remove;
    }
}
