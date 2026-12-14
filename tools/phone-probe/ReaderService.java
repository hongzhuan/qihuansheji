package com.hongzhuan.qihuansheji.probe;

import android.os.*;
import android.util.Xml;
import org.xmlpull.v1.XmlPullParser;
import java.io.*;
import java.util.concurrent.TimeUnit;

/** Shizuku UserService. No caller-supplied package, path, command or writes. */
public final class ReaderService extends Binder {
    static final String SOURCE = "com.miniclip.chickendinner.vivo";
    static final String TARGET = "com.hongzhuan.qihuansheji";
    static final String DESCRIPTOR = "com.hongzhuan.qihuansheji.probe.Check";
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
                ByteArrayOutputStream bytes = new ByteArrayOutputStream();
                byte[] buf = new byte[4096];
                for (int n; (n = stream.read(buf)) != -1;) {
                    if (bytes.size() + n > 512 * 1024) throw new IOException("文件过大，已停止");
                    bytes.write(buf, 0, n);
                }
                if (!p.waitFor(2, TimeUnit.SECONDS) || p.exitValue()!=0) continue;
                Bundle values = parse(bytes.toByteArray());
                if (!values.isEmpty()) return values;
            } finally { p.destroy(); }
        }
        throw new IOException("没有读取到进度。请确认原版已保存并退出，且设备支持 run-as。");
    }

    static Bundle parse(byte[] data) throws Exception {
        XmlPullParser x = Xml.newPullParser();
        x.setFeature(XmlPullParser.FEATURE_PROCESS_DOCDECL, false);
        x.setInput(new ByteArrayInputStream(data), "UTF-8");
        Bundle result = new Bundle();
        if (x.nextTag()!=XmlPullParser.START_TAG || !"map".equals(x.getName()))
            throw new IOException("不是游戏偏好文件");
        while (x.next()!=XmlPullParser.END_DOCUMENT) {
            if (x.getEventType()!=XmlPullParser.START_TAG || x.getDepth()!=2) continue;
            String k=x.getAttributeValue(null,"name");
            if (k==null || !k.matches("1|2|3|6|22|23|24|25|39|40|HeroChip|SuperHeroChip|FirstHitCount|FantasyCoins")) continue;
            if (result.containsKey(k)) throw new IOException("存档字段重复");
            if ("int".equals(x.getName())) result.putInt(k,Integer.parseInt(x.getAttributeValue(null,"value")));
            else if ("string".equals(x.getName())) result.putString(k,x.nextText());
        }
        return result;
    }
}
