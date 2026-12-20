using System;
using System.Reflection;
using UnityEngine;

class Events
{
    readonly MyAnimation model = new MyAnimation();
    readonly GameObject actor = new GameObject();
    readonly AnimEvent receiver = new AnimEvent();
    readonly AnimationClip clip;

    Events(AnimationClip clip)
    {
        this.clip = clip;
        receiver.transform = new Transform { parent = actor.transform };
        var animation = new Animation { receiver = receiver, clip = clip };
        model.List_Animationinfo.Add(new AnimationInfo { animation = animation });
        model.Set_Event("atk", "Fire", 5, actor);
        model.Set_Event(0, "atk", "Fire", 5, actor);
    }

    void Play(string expected)
    {
        actor.hits.Clear();
        foreach (var marker in clip.markers)
        {
            if (marker.objectReferenceParameter != clip || marker.time != 0.03f * marker.intParameter)
                throw new Exception("Marker target or frame changed");
            typeof(AnimEvent).GetMethod(marker.functionName).Invoke(receiver, new object[] { marker });
        }
        var actual = String.Join(",", actor.hits);
        if (actual != expected) throw new Exception("Expected [" + expected + "], got [" + actual + "]");
    }

    static void CheckClip(AnimationClip clip)
    {
        var animation = new Animation { clip = clip };
        var info = new AnimationInfo { animation = animation, PlayOnAwake = true };
        info.Init(new GameObject());
        if (info.pauseinfo == null || !info.List_ClipName.Contains("attack"))
            throw new Exception("Animation initialization incomplete");
        if (!clip)
        {
            info.Play();
            info.Pause();
            if (animation.plays != 0 || info.bSendAnimationEnd)
                throw new Exception("Unexpected empty clip playback");
            info.Play("attack");
        }
        if (animation.plays != 1 || !info.bSendAnimationEnd)
            throw new Exception("Named animation stopped working");
        info.Pause();
        if (animation.state.speed != 0) throw new Exception("Pause failed");
        info.Continue();
        if (animation.state.speed != 1) throw new Exception("Resume failed");
    }

    static int Main()
    {
        try
        {
            CheckClip(null);
            CheckClip(new AnimationClip { destroyed = true });
            CheckClip(new AnimationClip { name = "attack" });
            Console.WriteLine("PASS absent, destroyed and valid default clips, pause and resume");
            var clip = new AnimationClip();
            var a = new Events(clip);
            var b = new Events(clip);
            a.model.Set_Event("atk", "FireEffect", 5, a.actor);
            b.model.Set_Event("atk", "Fire", 8, b.actor);
            a.Play("Fire:5,FireEffect:5");
            b.Play("Fire:5,Fire:8");
            a.model.Del_Event(0, "atk", "Fire", 5, a.actor);
            a.Play("FireEffect:5");
            a.model.Set_Event("atk", "Fire", 5, a.actor);
            a.Play("Fire:5,FireEffect:5");
            a.receiver.transform.parent = b.actor.transform;
            a.Play("");
            a.receiver.transform.parent = a.actor.transform;
            a.Play("Fire:5,FireEffect:5");
            a.actor.destroyed = true;
            a.Play("");
            for (int i = 0; i < 10000; ++i)
            {
                var enemy = new Events(clip);
                enemy.Play("Fire:5");
                enemy.actor.destroyed = true;
            }
            b.Play("Fire:5,Fire:8");
            if (clip.markers.Count != 3) throw new Exception("Shared markers accumulated");
            clip.destroyed = true;
            var next = new Events(new AnimationClip());
            next.Play("Fire:5");
            var cache = typeof(AnimEvent).GetField("clipMarkers", BindingFlags.NonPublic | BindingFlags.Static);
            if (((System.Collections.IList)cache.GetValue(null)).Count != 1)
                throw new Exception("Unloaded clips still cached");
            Console.WriteLine("PASS 10,000 spawns, 3 shared markers, per-actor dispatch and clip reload");
            return 0;
        }
        catch (Exception e)
        {
            Console.Error.WriteLine(e);
            return 1;
        }
    }
}
