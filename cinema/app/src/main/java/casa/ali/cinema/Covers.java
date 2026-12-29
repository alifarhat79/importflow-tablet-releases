package casa.ali.cinema;
import android.graphics.*;
import android.net.Uri;
import android.util.LruCache;
import java.io.*;
import java.net.*;
import java.util.*;
import org.json.*;

final class Covers {
    final LruCache<String,Bitmap> cache=new LruCache<String,Bitmap>(14000){
        protected int sizeOf(String k,Bitmap b){return 1+b.getByteCount()/1024;}
    };
    static byte[] read(InputStream in,int limit)throws IOException{
        try(InputStream s=in;ByteArrayOutputStream out=new ByteArrayOutputStream()){
            byte[] buf=new byte[16384];
            for(int n;(n=s.read(buf))!=-1;){
                if(out.size()+n>limit)throw new IOException();
                out.write(buf,0,n);
            }
            return out.toByteArray();
        }
    }
    static byte[] get(String url,int limit)throws IOException{
        URL u=new URL(url);
        if(!u.getProtocol().equals("https")||!u.getHost().matches("(?i)([a-z0-9-]+\\.)*(strem\\.io|metahub\\.space|tmdb\\.org|media-amazon\\.com|stremio\\.com|stremio\\.link)"))throw new IOException();
        HttpURLConnection h=(HttpURLConnection)u.openConnection();
        h.setInstanceFollowRedirects(false);
        h.setConnectTimeout(4500); h.setReadTimeout(6000);
        try{
            if(h.getResponseCode()!=200)throw new IOException();
            return read(h.getInputStream(),limit);
        } finally{h.disconnect();}
    }
    static Bitmap decode(byte[] arr){
        BitmapFactory.Options o=new BitmapFactory.Options();
        o.inJustDecodeBounds=true; BitmapFactory.decodeByteArray(arr,0,arr.length,o);
        if(o.outWidth<1||o.outHeight<1)return null;
        o.inSampleSize=1;
        while(Math.max(o.outHeight,o.outWidth)/o.inSampleSize>690)o.inSampleSize*=2;
        o.inJustDecodeBounds=false;
        return BitmapFactory.decodeByteArray(arr,0,arr.length,o);
    }
    Bitmap backdrop(Disk disk,Title t,boolean series,String title,boolean web){
        String stem=t.path.substring(0,t.path.lastIndexOf('.'));
        String[] opts=series?new String[]{t.seriesRoot+"fanart",t.seriesRoot+"backdrop",t.seriesRoot+"banner"}:
             t.dir.equalsIgnoreCase(t.seriesRoot)?new String[]{stem+"-fanart",stem+"-backdrop"}:
             new String[]{stem+"-fanart",stem+"-backdrop",t.dir+"fanart",t.dir+"backdrop"};
        for(String key:opts){
            String path=disk.images.get(key.toLowerCase(Locale.ROOT));
            if(path==null)continue;
            Bitmap old=cache.get(path);if(old!=null)return old;
            try{
                Bitmap b=decode(read(disk.art(path),9000000));
                if(b!=null){cache.put(path,b);return b;}
            }catch(Exception ignored){}
        }
        return poster(disk,t,series,title,web);
    }
    Bitmap poster(Disk disk,Title t,boolean series,String title,boolean web){
        String stem=t.path.substring(0,t.path.lastIndexOf('.'));
        String[] opts=series?
            new String[]{t.seriesRoot+"poster",t.seriesRoot+"folder",t.seriesRoot+"cover",t.seriesRoot+title,t.dir+"poster",stem+"-poster",stem}:
            t.dir.equalsIgnoreCase(t.seriesRoot)?new String[]{stem+"-poster",stem}:
            new String[]{stem+"-poster",stem,t.dir+"poster",t.dir+"folder",t.dir+"cover"};
        for(String opt:opts){
            String pic=disk.images.get(opt.toLowerCase(Locale.ROOT));
            if(pic==null)continue;
            Bitmap b=cache.get(pic);
            if(b!=null)return b;
            try{
                b=decode(read(disk.art(pic),9000000));
                if(b!=null){cache.put(pic,b);return b;}
            }catch(Exception ignored){}
        }
        if(!web)return null;
        String q=series?Title.clean(title):title.equals(t.title)?t.query():title;
        if(q.isEmpty())return null;
        String key=(series?"series":"movie")+"/top/search="+Uri.encode(q)+".json";
        Bitmap old=cache.get(key); if(old!=null)return old;
        try{
            byte[] data=get("https://v3-cinemeta.strem.io/catalog/"+key,1500000);
            JSONArray a=new JSONObject(new String(data,"UTF-8")).getJSONArray("metas");
            JSONObject best=null; int score=-1;
            for(int i=0;i<a.length();i++){
                JSONObject obj=a.getJSONObject(i);
                if(!obj.optString("poster").startsWith("https://"))continue;
                String n=Title.norm(obj.optString("name"));
                String year=obj.optString("releaseInfo");
                int s=n.equals(Title.norm(q))?5:0;
                if(year.length()>=4&&title.contains(year.substring(0,4)))s+=2;
                if(s>=5&&s>score){best=obj;score=s;}
            }
            if(best!=null){
                Bitmap b=decode(get(best.getString("poster"),5500000));
                if(b!=null){cache.put(key,b);return b;}
            }
        }catch(Exception ignored){}
        return null;
    }
}