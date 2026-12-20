// Stand-in for Unity's native calls, compiled separately as UnityEngine.dll.
// No game classes or event registration / dispatch logic live here.
using System;
using System.Collections.Generic;

namespace UnityEngine
{
    public class Object
    {
        public string name { get; set; }
        public bool destroyed;
        public static implicit operator bool(Object x) { return !ReferenceEquals(x, null) && !x.destroyed; }
        public static bool operator ==(Object a, Object b) { return ReferenceEquals(a, b) || (!a && !b); }
        public static bool operator !=(Object a, Object b) { return !(a == b); }
        public override bool Equals(object x) { return ReferenceEquals(this, x); }
        public override int GetHashCode() { return base.GetHashCode(); }
    }

    public class Transform : Object
    {
        public Transform parent;
        public bool IsChildOf(Transform t) { return t == parent; }
    }

    public class Component : Object
    {
        public Transform transform { get; set; }
        public Component receiver;
        public Component GetComponent(Type type) { return type.IsInstanceOfType(receiver) ? receiver : null; }
    }

    public class MonoBehaviour : Component {}

    public class GameObject : Object
    {
        public Transform transform { get; set; }
        public List<string> hits = new List<string>();
        public GameObject() { transform = new Transform(); }
        public void SendMessage(string name, object payload)
        {
            var e = (AnimationEvent)payload;
            if (e.objectReferenceParameter != this) throw new Exception("Wrong actor");
            hits.Add(name + ":" + e.intParameter);
        }
    }

    public class AnimationEvent
    {
        public string functionName { get; set; }
        public string stringParameter { get; set; }
        public Object objectReferenceParameter { get; set; }
        public int intParameter { get; set; }
        public float time { get; set; }
    }

    public class AnimationClip : Object
    {
        public List<AnimationEvent> markers = new List<AnimationEvent>();
        public void AddEvent(AnimationEvent e) { markers.Add(e); }
    }

    public static class Debug
    {
        public static void LogError(object message) { throw new Exception(message.ToString()); }
    }

    public class AnimationState
    {
        public string name { get; set; }
        public float speed { get; set; }
    }

    public class Animation : Component, System.Collections.IEnumerable
    {
        public AnimationClip clip { get; set; }
        public AnimationState state = new AnimationState { name = "attack", speed = 1 };
        public int plays;
        public System.Collections.IEnumerator GetEnumerator() { yield return state; }
        public AnimationState this[string key] { get { return key == state.name ? state : null; } }
        public bool Play(string key)
        {
            if (key != state.name) throw new Exception("Invalid clip name");
            plays++;
            return true;
        }
        public void Stop() {}
        public AnimationClip GetClip(string name) { return clip; }
    }
}
