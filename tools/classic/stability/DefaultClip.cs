using System;
using System.Linq;
using Mono.Cecil;
using Mono.Cecil.Cil;

// Only the patcher references Cecil. All inserted code uses the original
// Unity 4 / Mono API, including UnityEngine.Object's native null check.
public static class DefaultClip
{
    public static void Apply(ModuleDefinition module)
    {
        var type = module.GetType("AnimationInfo");
        var init = type.Methods.Single(m => m.Name == "Init");
        var code = init.Body.Instructions;
        var name = code.Single(i => (i.Operand as MethodReference)?.Name == "get_name"
            && ((MethodReference)i.Operand).DeclaringType.FullName == "UnityEngine.Object");
        var equals = (MethodReference)code.Single(i =>
            (i.Operand as MethodReference)?.Name == "op_Equality").Operand;
        if ((name.Previous.Operand as MethodReference)?.Name != "get_clip" ||
            (name.Next.Operand as FieldReference)?.Name != "clip_nowPlay")
            throw new InvalidOperationException("Unexpected AnimationInfo.Init");

        // clip_nowPlay = animation.clip == null ? "" : animation.clip.name;
        // Still initialize PauseInfo, callbacks and explicitly named states.
        var il = init.Body.GetILProcessor();
        il.InsertBefore(name, il.Create(OpCodes.Dup));
        il.InsertBefore(name, il.Create(OpCodes.Ldnull));
        il.InsertBefore(name, il.Create(OpCodes.Call, equals));
        il.InsertBefore(name, il.Create(OpCodes.Brfalse, name));
        il.InsertBefore(name, il.Create(OpCodes.Pop));
        il.InsertBefore(name, il.Create(OpCodes.Ldstr, ""));
        il.InsertBefore(name, il.Create(OpCodes.Br, name.Next));

        // Never send a synthetic end event for a missing default clip or
        // index animation[""] while pausing. Later named clips still work.
        var play = type.Methods.Single(m => m.Name == "Play" && m.Parameters.Count == 1);
        var pause = type.Methods.Single(m => m.Name == "Pause");
        var current = type.Fields.Single(f => f.Name == "clip_nowPlay");
        var length = (MethodReference)module.GetType("MyAnimation").Methods
            .Single(m => m.Name == "Play" && m.Parameters.Count == 2)
            .Body.Instructions.Single(i => (i.Operand as MethodReference)?.Name == "get_Length").Operand;
        foreach (var method in new[] { play, pause })
        {
            il = method.Body.GetILProcessor();
            var first = method.Body.Instructions.First();
            var last = method.Body.Instructions.Last();
            if (last.OpCode != OpCodes.Ret) throw new InvalidOperationException(method.FullName);
            for (int n = 0; n < 2; n++)
            {
                il.InsertBefore(first, il.Create(method == play ? OpCodes.Ldarg_1 : OpCodes.Ldarg_0));
                if (method == pause) il.InsertBefore(first, il.Create(OpCodes.Ldfld, current));
                if (n == 1) il.InsertBefore(first, il.Create(OpCodes.Callvirt, length));
                il.InsertBefore(first, il.Create(OpCodes.Brfalse, last));
            }
        }
    }
}
