package com.hongzhuan.qihuansheji.probe;

import android.util.Xml;
import org.xmlpull.v1.XmlPullParser;
import java.io.*;
import java.security.MessageDigest;
import java.util.*;
import java.util.regex.Pattern;

/** Only gameplay fields in the Unity preferences file cross the package boundary. */
final class Save {
    static final int LIMIT=512*1024;
    private static final Pattern KEYS=Pattern.compile(
        "[0-9]{1,3}[ABC]?|HeroChip|SuperHeroChip|FirstHitCount|FantasyCoins|SelectHeroID|"+
        "GetLstPlayTime|PlaySpinCount|SpentRMB|GetLastSignTime|RewardSing[0-9]+|NowGmaeVersion|"+
        "UnStageID|UnlockTargetPrice|isBuyBeginnerPack|English|needMoreFantasyCoins");
    private static final int FORMAT=0x51485301;
    private static final String[] DIGITS={"*^f_819z3a","5%t@ms4eqb","f6^r7d2vnq","@8!6yj5%ka","utz59mqcgl"};
    static boolean allowed(String k){return k!=null && KEYS.matcher(k).matches();}
    static void require(boolean ok,String msg)throws IOException{if(!ok)throw new IOException(msg);}

    static byte[] bytes(InputStream in)throws IOException{
        require(in!=null,"无法打开文件");
        ByteArrayOutputStream buf=new ByteArrayOutputStream();
        byte[] chunk=new byte[8192];
        for(int n;(n=in.read(chunk))!=-1;){
            require(buf.size()+n<=LIMIT,"文件超过 512 KB");
            buf.write(chunk,0,n);
        }
        return buf.toByteArray();
    }
    static Map<String,Object> parse(byte[] xml)throws Exception{
        XmlPullParser x=Xml.newPullParser();
        x.setFeature(XmlPullParser.FEATURE_PROCESS_DOCDECL,false);
        x.setInput(new ByteArrayInputStream(xml),"UTF-8");
        Map<String,Object> result=new TreeMap<>();
        require(x.nextTag()==2 && "map".equals(x.getName()),"无法识别游戏偏好文件");
        while(x.next()!=XmlPullParser.END_DOCUMENT){
            if(x.getEventType()!=XmlPullParser.START_TAG || x.getDepth()!=2)continue;
            String k=x.getAttributeValue(null,"name");
            if(!allowed(k))continue;
            require(!result.containsKey(k),"存档字段重复");
            String value=x.getAttributeValue(null,"value");
            switch(x.getName()){
                case "int":result.put(k,Integer.valueOf(value));break;
                case "float":result.put(k,Float.valueOf(value));break;
                case "string":result.put(k,x.nextText());break;
                default:throw new IOException("不支持的游戏字段类型");
            }
        }
        return result;
    }

    static byte[] pack(Map<String,Object> values)throws Exception{
        ByteArrayOutputStream buf=new ByteArrayOutputStream();
        DataOutputStream s=new DataOutputStream(buf);
        s.writeInt(FORMAT);
        s.writeInt(values.size());
        for(Map.Entry<String,Object> e:new TreeMap<>(values).entrySet()){
            require(allowed(e.getKey()),"非游戏进度字段");
            s.writeUTF(e.getKey());
            Object v=e.getValue();
            if(v instanceof Integer){s.writeByte(1);s.writeInt((Integer)v);}
            else if(v instanceof Float){s.writeByte(2);s.writeFloat((Float)v);}
            else if(v instanceof String){
                s.writeByte(3);
                byte[] b=((String)v).getBytes("UTF-8");
                s.writeInt(b.length);s.write(b);
            }else throw new IOException("不支持的游戏字段类型");
        }
        s.write(MessageDigest.getInstance("SHA-256").digest(buf.toByteArray()));
        require(buf.size()<=LIMIT,"存档过大");
        return buf.toByteArray();
    }

    static Map<String,Object> unpack(byte[] data)throws Exception{
        require(data.length>=40 && data.length<=LIMIT,"文件不完整");
        int end=data.length-32;
        byte[] payload=Arrays.copyOf(data,end);
        require(MessageDigest.isEqual(MessageDigest.getInstance("SHA-256").digest(payload),
            Arrays.copyOfRange(data,end,data.length)),"存档校验失败，请使用完整的备份");
        DataInputStream s=new DataInputStream(new ByteArrayInputStream(payload));
        require(s.readInt()==FORMAT,"不是兼容的奇幻射击存档");
        int count=s.readInt();
        require(count>=0 && count<=4096,"字段数量异常");
        Map<String,Object> m=new TreeMap<>();
        for(int i=0;i<count;i++){
            String k=s.readUTF();
            require(allowed(k)&&!m.containsKey(k),"字段不受支持或重复");
            switch(s.readUnsignedByte()){
                case 1:m.put(k,s.readInt());break;
                case 2:float f=s.readFloat();require(!Float.isInfinite(f)&&!Float.isNaN(f),"非法数值");m.put(k,f);break;
                case 3:int n=s.readInt();require(n>=0&&n<=s.available(),"字段被截断");
                    byte[] b=new byte[n];s.readFully(b);
                    String str=new String(b,"UTF-8");
                    require(Arrays.equals(str.getBytes("UTF-8"),b)&&str.indexOf('\0')<0,"文字编码错误");
                    m.put(k,str);break;
                default:throw new IOException("字段类型错误");
            }
        }
        require(s.available()==0,"文件尾异常");
        return m;
    }

    static int decode(String text)throws IOException{
        require(text.length()>=3&&text.length()<=13&&text.charAt(1)=='+',"进度校验码格式错误");
        int table=text.charAt(0)-'0';
        require(table>=0&&table<DIGITS.length,"未知存档编码");
        boolean negative=text.charAt(2)=='-';
        int start=negative?3:2;
        require(text.length()>start,"进度校验码缺失");
        long v=0;
        for(int i=text.length()-1;i>=start;i--){
            int d=DIGITS[table].indexOf(text.charAt(i));
            require(d>=0,"进度校验码错误");v=v*10+d;
        }
        if(negative)v=-v;
        require(v==(int)v,"进度数值越界");
        return (int)v;
    }
    static void validate(Map<String,Object> m)throws Exception{
        for(String k:new String[]{"1","2","3","11","12","17","18","33","34","35","39","49","54",
                    "HeroChip","SuperHeroChip","FirstHitCount","FantasyCoins","PlaySpinCount","SelectHeroID"})
            require(!m.containsKey(k)||m.get(k) instanceof Integer,"数值字段格式错误 "+k);
        for(String k:new String[]{"9","10"})
            require(!m.containsKey(k)||m.get(k) instanceof Float,"音量字段格式错误");
        for(String k:new String[]{"0","4","5","6","8","20","21","25","27","28","29","30","31","37","38","43","44","52"})
            require(m.get(k) instanceof String,"缺少必要进度记录 "+k);
        require("2.16".equals(m.get("0")),"暂不支持该游戏存档版本");
        for(String[] pair:new String[][]{{"1","24"},{"2","22"},{"3","23"},{"39","40"},{"49","50"}}){
            if(pair[0].equals("49")&&!m.containsKey("49")&&!m.containsKey("50"))continue;
            Object v=m.get(pair[0]),mirror=m.get(pair[1]);
            require(v instanceof Integer && mirror instanceof String && (Integer)v==decode((String)mirror),
                "金币、击杀或星级校验失败");
        }
        String[] heroes=m.get("25").toString().split(",");
        String[] encoded=m.get("6").toString().split(",");
        require(heroes.length>0&&heroes.length==encoded.length,"英雄记录不完整");
        for(int i=0;i<heroes.length;i++){
            String[] a=heroes[i].split(";"),b=encoded[i].split(";");
            require(a.length==2&&b.length==2&&a[0].equals(""+decode(b[0]))&&a[1].equals(""+decode(b[1])),
                    "英雄记录校验失败");
        }
        StringBuilder md5=new StringBuilder();
        for(byte b:MessageDigest.getInstance("MD5").digest((m.get("21")+"coldcool").getBytes("UTF-8")))
            md5.append(String.format(Locale.ROOT,"%02x",b&255));
        require(md5.toString().equalsIgnoreCase((String)m.get("52")),"道具记录校验失败");
    }
    static String summary(Map<String,Object> m){
        if(m.isEmpty())return "尚无游戏进度";
        return "普通金币  "+m.get("2")+"    击杀  "+m.get("1")+"    英雄  "+
            (m.get("25") instanceof String?m.get("25").toString().split(",").length:"—");
    }
}
