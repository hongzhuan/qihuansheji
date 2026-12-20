using System;
using Mono.Cecil;
using Mono.Cecil.Cil;
using static Mono.Cecil.Cil.OpCodes;

// Unity 4 has AddEvent but no way to remove events from a shared clip.
// Keep the original, target-bearing events on their own model. Only install
// one target-free marker per (clip, channel, animation, callback, frame).
public static class AnimationEvents
{
    private static Instruction At(MethodDefinition method, int offset)
    {
        foreach (var i in method.Body.Instructions)
            if (i.Offset == offset) return i;
        throw new InvalidOperationException(method.FullName);
    }

    private static MethodReference Ref(MethodDefinition method, int offset)
    {
        return (MethodReference)At(method, offset).Operand;
    }

    private static MethodDefinition Method(TypeDefinition type, string name, int count)
    {
        foreach (var m in type.Methods)
            if (m.Name == name && m.Parameters.Count == count) return m;
        throw new InvalidOperationException(type.Name + "." + name);
    }

    public static void Apply(ModuleDefinition module)
    {
        var my = module.GetType("MyAnimation");
        var receiver = module.GetType("AnimEvent");
        var set = Method(my, "Set_Event", 5);
        var remove = Method(my, "Del_Event", 5);
        var dispatch = Method(receiver, "onAnimationEvent", 1);
        var list = (FieldReference)At(set, 0x15e).Operand;
        var animation = ((FieldReference)At(set, 0x0c).Operand).FieldType;
        var clip = set.Body.Variables[0].VariableType;
        var evt = set.Body.Variables[4].VariableType;
        var add = At(set, 0x158);
        if (Ref(set, 0x158).Name != "AddEvent" || list.Name != "EventList" ||
            At(set, 0x11).OpCode != Ldarg_2 || Ref(remove, 0x96).Name != "RemoveAt")
            throw new InvalidOperationException("Unexpected MyAnimation layout");

        MethodReference component = null;
        foreach (var member in module.GetMemberReferences())
            if (member.FullName == "UnityEngine.Component UnityEngine.Component::GetComponent(System.Type)")
                component = (MethodReference)member;
        if (component == null) throw new InvalidOperationException("Missing Component.GetComponent");

        var bindings = new FieldDefinition("modelEvents", FieldAttributes.Private, list.FieldType);
        var markers = new FieldDefinition("clipMarkers", FieldAttributes.Private | FieldAttributes.Static, list.FieldType);
        receiver.Fields.Add(bindings);
        receiver.Fields.Add(markers);
        var bind = new MethodDefinition("BindClipMarker", MethodAttributes.Assembly | MethodAttributes.Static, evt);
        bind.Parameters.Add(new ParameterDefinition(animation));
        bind.Parameters.Add(new ParameterDefinition(clip));
        bind.Parameters.Add(new ParameterDefinition(list.FieldType));
        bind.Parameters.Add(new ParameterDefinition(evt));
        receiver.Methods.Add(bind);
        bind.Body.InitLocals = true;
        bind.Body.Variables.Add(new VariableDefinition(module.TypeSystem.Int32));
        bind.Body.Variables.Add(new VariableDefinition(evt));
        bind.Body.Variables.Add(new VariableDefinition(receiver));
        var il = bind.Body.GetILProcessor();
        var start = Instruction.Create(Ldsfld, markers);
        var next = Instruction.Create(Ldloc_0);
        var check = Instruction.Create(Ldloc_0);
        var live = Instruction.Create(Ldloc_1);
        var absent = Instruction.Create(Ldnull);
        // Animation events are delivered on the object owning the Animation
        // component. Its model list is also updated by the game's Del_Event.
        il.Emit(Ldarg_0);
        il.Emit(Ldtoken, receiver);
        il.Emit(Call, Ref(set, 0x4a));
        il.Emit(Callvirt, component);
        il.Emit(Isinst, receiver);
        il.Emit(Stloc_2);
        il.Emit(Ldloc_2);
        il.Emit(Call, Ref(set, 0x19)); // Unity's null/destroyed check
        il.Emit(Brfalse, absent);
        il.Emit(Ldloc_2);
        il.Emit(Ldarg_2);
        il.Emit(Stfld, bindings);
        il.Emit(Ldsfld, markers);
        il.Emit(Brtrue, start);
        il.Emit(Newobj, Ref(Method(my, ".ctor", 0), 0x12));
        il.Emit(Stsfld, markers);
        // Keep only marker metadata. AnimationEvent stores the asset through
        // its native object reference, never a managed reference to an actor.
        // Prune unloaded assets while looking up the next marker.
        il.Append(start);
        il.Emit(Callvirt, Ref(remove, 0xab));
        il.Emit(Stloc_0);
        il.Emit(Br, check);
        il.Append(next);
        il.Emit(Ldc_I4_1);
        il.Emit(Sub);
        il.Emit(Stloc_0);
        il.Emit(Ldsfld, markers);
        il.Emit(Ldloc_0);
        il.Emit(Callvirt, Ref(remove, 0x40));
        il.Emit(Stloc_1);
        il.Emit(Ldloc_1);
        il.Emit(Callvirt, Ref(set, 0xbc));
        il.Emit(Call, Ref(set, 0x19));
        il.Emit(Brtrue, live);
        il.Emit(Ldsfld, markers);
        il.Emit(Ldloc_0);
        il.Emit(Callvirt, Ref(remove, 0x96));
        il.Emit(Br, check);
        il.Append(live);
        il.Emit(Callvirt, Ref(set, 0xbc));
        il.Emit(Ldarg_1);
        il.Emit(Call, Ref(set, 0xc6));
        il.Emit(Brfalse, check);
        Match(il, set, Ldarg_3, check);
        il.Append(absent);
        il.Emit(Ret);
        il.Append(check);
        il.Emit(Brtrue, next);

        // Do not mutate the original event. DebutEffect, for example, reads
        // objectReferenceParameter and requires the actual enemy GameObject.
        il.Emit(Newobj, Ref(set, 0xe0));
        il.Emit(Stloc_1);
        il.Emit(Ldloc_1);
        il.Emit(Ldstr, "onSharedAnimationEvent");
        il.Emit(Callvirt, Ref(set, 0xee));
        il.Emit(Ldloc_1);
        il.Emit(Ldarg_1);
        il.Emit(Callvirt, Ref(set, 0xfa));
        il.Emit(Ldloc_1);
        il.Emit(Ldarg_3);
        il.Emit(Callvirt, Ref(set, 0xac));
        il.Emit(Callvirt, Ref(set, 0x106));
        il.Emit(Ldloc_1);
        il.Emit(Ldarg_3);
        il.Emit(Callvirt, Ref(set, 0x5b));
        il.Emit(Callvirt, Ref(set, 0x13d));
        il.Emit(Ldloc_1);
        il.Emit(Ldc_R4, (float)At(set, 0x144).Operand);
        il.Emit(Ldarg_3);
        il.Emit(Callvirt, Ref(set, 0xac));
        il.Emit(Conv_R4);
        il.Emit(Mul);
        il.Emit(Callvirt, Ref(set, 0x150));
        il.Emit(Ldsfld, markers);
        il.Emit(Ldloc_1);
        il.Emit(Callvirt, Ref(set, 0x165));
        il.Emit(Ldloc_1);
        il.Emit(Ret);

        var route = new MethodDefinition("onSharedAnimationEvent", MethodAttributes.Public, module.TypeSystem.Void);
        route.Parameters.Add(new ParameterDefinition(evt));
        receiver.Methods.Add(route);
        route.Body.InitLocals = true;
        route.Body.Variables.Add(new VariableDefinition(module.TypeSystem.Int32));
        route.Body.Variables.Add(new VariableDefinition(evt));
        il = route.Body.GetILProcessor();
        var ret = Instruction.Create(Ret);
        var loop = Instruction.Create(Ldarg_0);
        var incr = Instruction.Create(Ldloc_0);
        il.Emit(Ldarg_0);
        il.Emit(Ldfld, bindings);
        il.Emit(Brfalse, ret);
        il.Append(loop);
        il.Emit(Ldfld, bindings);
        il.Emit(Callvirt, Ref(remove, 0xab));
        il.Emit(Ldloc_0);
        il.Emit(Ble, ret);
        il.Emit(Ldarg_0);
        il.Emit(Ldfld, bindings);
        il.Emit(Ldloc_0);
        il.Emit(Callvirt, Ref(remove, 0x40));
        il.Emit(Stloc_1);
        Match(il, set, Ldarg_1, incr);
        il.Emit(Ldarg_0);
        il.Emit(Ldloc_1);
        il.Emit(Callvirt, dispatch); // original null, hierarchy and SendMessage checks
        il.Append(incr);
        il.Emit(Ldc_I4_1);
        il.Emit(Add);
        il.Emit(Stloc_0);
        il.Emit(Br, loop);
        il.Append(ret);

        // Preserve Set_Event's original per-target deduplication. Only skip
        // the native AddEvent for an existing marker, not EventList.Add.
        var owner = new VariableDefinition(animation);
        var marker = new VariableDefinition(evt);
        set.Body.Variables.Add(owner);
        set.Body.Variables.Add(marker);
        il = set.Body.GetILProcessor();
        il.InsertBefore(At(set, 0x11), il.Create(Dup));
        il.InsertBefore(At(set, 0x11), il.Create(Stloc, owner));
        var register = At(set, 0x155);
        il.InsertBefore(register, il.Create(Ldloc, owner));
        il.InsertBefore(register, il.Create(Ldloc_0));
        il.InsertBefore(register, il.Create(Ldarg_0));
        il.InsertBefore(register, il.Create(Ldfld, list));
        il.InsertBefore(register, il.Create(Ldloc, set.Body.Variables[4]));
        il.InsertBefore(register, il.Create(Call, bind));
        il.InsertBefore(register, il.Create(Stloc, marker));
        il.InsertBefore(register, il.Create(Ldloc, marker));
        il.InsertBefore(register, il.Create(Brfalse, add.Next));
        add.Previous.Operand = marker;
    }

    // The original string parameter combines channel, animation and callback.
    private static void Match(ILProcessor il, MethodDefinition set, OpCode incoming, Instruction mismatch)
    {
        il.Emit(Ldloc_1);
        il.Emit(Callvirt, Ref(set, 0xac));
        il.Emit(incoming);
        il.Emit(Callvirt, Ref(set, 0xac));
        il.Emit(Bne_Un, mismatch);
        il.Emit(Ldloc_1);
        il.Emit(Callvirt, Ref(set, 0x5b));
        il.Emit(incoming);
        il.Emit(Callvirt, Ref(set, 0x5b));
        il.Emit(Call, Ref(set, 0x93));
        il.Emit(Brfalse, mismatch);
    }
}
