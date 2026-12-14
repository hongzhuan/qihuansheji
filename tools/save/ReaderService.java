package com.hongzhuan.qihuansheji.probe;

import android.os.*;
import java.util.Map;

import java.io.*;
import java.util.concurrent.TimeUnit;

/** Shizuku UserService. No caller-supplied package, path, command or writes. */
public final class ReaderService extends Binder {
    static final String SOURCE = "com.miniclip.chickendinner.vivo";
    static final String TARGET = "com.hongzhuan.qihuansheji";
    static final String DESCRIPTOR = "com.hongzhuan.qihuansheji.probe.Migration";
    static final int CHECK = IBinder.FIRST_CALL_TRANSACTION;

    @Override protected boolean onTransact(int code, Parcel in, Parcel out, int flags)
            throws RemoteException {
        if (code == 16777115) { System.exit(0); return true; }
        if (code != CHECK) return super.onTransact(code, in, out, flags);
        in.enforceInterface(DESCRIPTOR);
        Bundle result = new Bundle();
        try {
            if (android.os.Process.myUid() != 2000) throw new IOException("仅支持无线调试模式");
            result = readProgress();
        } catch (Exception e) {
            result.clear();
            result.putString("error", e instanceof IOException ? e.getMessage() : "无法识别存档格式");
        }
        out.writeNoException();
        out.writeBundle(result);
        return true;
    }

    private static Bundle readProgress() throws Exception {
        for (String suffix : new String[]{".xml", ".v2.playerprefs.xml"}) {
            java.lang.Process p = new ProcessBuilder("/system/bin/run-as", SOURCE,
                    "/system/bin/cat", "shared_prefs/" + SOURCE + suffix).start();
            try (InputStream stream = p.getInputStream()) {
                byte[] data = Save.bytes(stream);
                if (!p.waitFor(2, TimeUnit.SECONDS) || p.exitValue()!=0) continue;
                Map<String,Object> values = Save.parse(data);
                if (values.isEmpty()) continue;
                Save.validate(values);
                Bundle b = new Bundle();
                b.putByteArray("save",Save.pack(values));
                return b;
            } finally { p.destroy(); }
        }
        throw new IOException("没有读取到进度。请确认原版已保存并退出，且设备支持 run-as。");
    }

}
