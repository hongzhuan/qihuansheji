package com.hongzhuan.qihuansheji.probe;

import java.io.*;
import java.nio.file.*;
import java.util.*;

/** Host-only fault injection. Never included in the APK. Input is an exported .qhsave. */
public final class RecoveryTest {
    static class TestStore implements Snapshots.Store {
        Map<String,Object> state=new TreeMap<>();
        int writes,failures;
        boolean interrupt,corrupt;
        public Map<String,Object> current(){return new TreeMap<>(state);}
        public void replace(Map<String,Object> values)throws Exception{
            writes++;state=new TreeMap<>(values);
            if(interrupt){interrupt=false;throw new Error("simulated process death");}
            if(failures>0){failures--;throw new IOException("disk full");}
            if(corrupt){corrupt=false;state.remove("1");}
        }
    }
    interface Scenario {void run()throws Exception;}
    static void rejected(Scenario scenario)throws Exception{
        try{scenario.run();throw new AssertionError("accepted invalid input");}
        catch(IOException expected){}
    }
    static void check(boolean expr){if(!expr)throw new AssertionError();}
    public static void main(String[] args)throws Exception{
        byte[] bytes=Files.readAllBytes(Paths.get(args[0]));
        Map<String,Object> original=Save.unpack(bytes);
        Save.validate(original);
        check(Arrays.equals(bytes,Save.pack(original)));
        for(int k=0;k<bytes.length;k++){
            bytes[k]^=1;rejected(()->Save.unpack(bytes));bytes[k]^=1;
        }
        rejected(()->Save.unpack(Arrays.copyOf(bytes,bytes.length-1)));
        Map<String,Object> broken=new TreeMap<>(original);
        broken.put("2",Integer.MAX_VALUE);
        rejected(()->Save.validate(broken));
        broken.put("outside.preferences","no");
        rejected(()->Save.pack(broken));
        Map<String,Object> other=new TreeMap<>(original);
        other.put("9",0.25f);other.put("10",0.55f);
        TestStore disk=new TestStore();
        disk.state.putAll(original);
        File folder=Files.createTempDirectory("qh-rollback-").toFile();
        Snapshots s=new Snapshots(folder,disk);
        rejected(()->s.apply(original,broken,false));
        rejected(()->s.apply(other,other,false));
        rejected(()->s.apply(original,original,false));
        check(disk.writes==0);
        File blocked=new File(folder,"not-a-directory");check(blocked.createNewFile());
        Snapshots bad=new Snapshots(blocked,disk);
        rejected(()->bad.apply(original,other,false));check(disk.writes==0);
        disk.failures=1;
        rejected(()->s.apply(original,other,false));
        check(disk.state.equals(original)&&!s.pending.exists());
        disk.corrupt=true;
        rejected(()->s.apply(original,other,false));
        check(disk.state.equals(original)&&!s.pending.exists());
        disk.failures=2;
        rejected(()->s.apply(original,other,false));
        check(s.pending.exists()&&s.recover()&&disk.state.equals(original));
        disk.interrupt=true;
        try{s.apply(original,other,false);throw new AssertionError();}
        catch(Error fatal){check("simulated process death".equals(fatal.getMessage()));}
        check(disk.state.equals(other)&&s.pending.exists());
        Snapshots restarted=new Snapshots(folder,disk);
        check(restarted.recover()&&disk.state.equals(original)&&!s.pending.exists());
        restarted.apply(original,other,false);check(disk.state.equals(other));
        restarted.apply(other,original,true);check(disk.state.equals(original));
        check(!restarted.recover());
        System.out.println("PASS checksum x"+bytes.length+", truncated, fields, stale, no-op, backup failure, write failure, read-back mismatch, retry rollback, process death, restore");
    }
}
