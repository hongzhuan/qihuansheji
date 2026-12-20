using System;
using System.Linq;
using Mono.Cecil;
using Mono.Cecil.Cil;

public static class DropLabels
{
    public static void Apply(ModuleDefinition module)
    {
        var ui = module.GetType("UIManager");
        var method = ui.Methods.Single(m => m.Name == "SetDropText");
        var body = method.Body;
        var end = body.Instructions.Last();
        if (end.OpCode != OpCodes.Ret ||
            (end.Previous.Operand as MethodReference)?.FullName != "System.Void UILabel::set_text(System.String)" ||
            !body.Instructions.Any(i => i.OpCode == OpCodes.Ldstr && (string)i.Operand == "Prefabs/DropLabel") ||
            body.Instructions.Single(i => i.OpCode == OpCodes.Stloc_1).Previous.Previous.Operand
                is not MethodReference { FullName: "UnityEngine.Object UnityEngine.Object::Instantiate(UnityEngine.Object)" })
            throw new InvalidOperationException("Unexpected UIManager.SetDropText clone or return sequence");

        // Reuse the game's own generic GetComponent reference and Unity version.
        var getLabel = (GenericInstanceMethod)end.Previous.Previous.Previous.Operand;
        var getFade = new GenericInstanceMethod(getLabel.ElementMethod);
        getFade.GenericArguments.Add(module.GetType("TweenAlpha"));
        var tween = module.GetType("UITweener");
        var events = module.GetType("EventDelegate");
        var callback = events.NestedTypes.Single(t => t.Name == "Callback");
        var add = events.Methods.Single(m => m.Name == "Add" && m.Parameters.Count == 3 &&
            m.Parameters[1].ParameterType == callback && m.Parameters[2].ParameterType.MetadataType == MetadataType.Boolean);

        // NGUI sets current to the tweener being completed before executing onFinished.
        // Only our new DropLabel clone registers this callback. No reference is kept
        // to the pickup, camera, shared prefab, or any other label.
        var cleanup = new MethodDefinition("ReleaseDropLabel",
            MethodAttributes.Private | MethodAttributes.Static, module.TypeSystem.Void);
        ui.Methods.Add(cleanup);
        var tail = cleanup.Body.GetILProcessor();
        tail.Emit(OpCodes.Ldsfld, tween.Fields.Single(f => f.Name == "current"));
        tail.Emit(OpCodes.Callvirt, (MethodReference)module.GetMemberReferences().Single(r =>
            r.FullName == "UnityEngine.GameObject UnityEngine.Component::get_gameObject()"));
        tail.Emit(OpCodes.Call, (MethodReference)module.GetMemberReferences().Single(r =>
            r.FullName == "System.Void UnityEngine.Object::Destroy(UnityEngine.Object)"));
        tail.Emit(OpCodes.Ret);

        // The prefab's unscaled alpha fade lasts 2 seconds, longer than both other
        // tweens. A delayed Destroy would use game time and cut it short at 2x.
        var il = body.GetILProcessor();
        il.InsertBefore(end, il.Create(OpCodes.Ldloc_1));
        il.InsertBefore(end, il.Create(OpCodes.Callvirt, getFade));
        il.InsertBefore(end, il.Create(OpCodes.Ldfld, tween.Fields.Single(f => f.Name == "onFinished")));
        il.InsertBefore(end, il.Create(OpCodes.Ldnull));
        il.InsertBefore(end, il.Create(OpCodes.Ldftn, cleanup));
        il.InsertBefore(end, il.Create(OpCodes.Newobj, callback.Methods.Single(m => m.Name == ".ctor")));
        il.InsertBefore(end, il.Create(OpCodes.Ldc_I4_1)); // oneShot
        il.InsertBefore(end, il.Create(OpCodes.Call, add));
    }
}
