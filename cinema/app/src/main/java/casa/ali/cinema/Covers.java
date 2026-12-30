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
    static byte[] get(String url,int limit)throws IOException{return get(url,limit,4);}
    static byte[] get(String url,int limit,int hops)throws IOException{
        URL u=new URL(url);
        if(!u.getProtocol().equals("https")||!u.getHost().matches("(?i)([a-z0-9-]+\\.)*(strem\\.io|metahub\\.space|tmdb\\.org|media-amazon\\.com|stremio\\.com|stremio\\.link|stremio\\.net|imdb\\.com|metahub\\.space|media-amazon\\.com)"))throw new IOException();
        HttpURLConnection h=(HttpURLConnection)u.openConnection();
        h.setInstanceFollowRedirects(false);
        h.setConnectTimeout(4500); h.setReadTimeout(6000);
        try{
            int status=h.getResponseCode();
            if(status>=300&&status<400&&hops>0&&h.getHeaderField("Location")!=null)
                return get(new URL(u,h.getHeaderField("Location")).toString(),limit,hops-1);
            if(status!=200)throw new IOException();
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
    Bitmap local(Disk disk,Title t,boolean series,String title){
        String stem=t.path.substring(0,t.path.lastIndexOf('.'));
        String[] opts=series?
            new String[]{t.seriesRoot+"poster",t.seriesRoot+"folder",t.seriesRoot+"cover",t.seriesRoot+"fanart",t.seriesRoot+title,t.dir+"poster",stem+"-poster",stem}:
            t.dir.equalsIgnoreCase(t.seriesRoot)?new String[]{stem+"-poster",stem,stem+".poster",stem+"-thumb",stem+"-fanart",t.dir+title,t.dir+Title.lookup(title)}:
            new String[]{stem+"-poster",stem,t.dir+"poster",t.dir+"folder",t.dir+"cover",t.dir+"fanart",stem+"-fanart"};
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
        return null;
    }
    File dir;
    final Set<String> misses=java.util.concurrent.ConcurrentHashMap.newKeySet();
    void init(File base){
        dir=new File(base,"covers14");
        dir.mkdirs();
    }
    File location(String key){
        return new File(dir,UUID.nameUUIDFromBytes(key.getBytes(java.nio.charset.StandardCharsets.UTF_8))+".jpg");
    }
    Bitmap known(String key){
        Bitmap b=cache.get(key);if(b!=null)return b;
        File f=location(key);
        if(f.isFile()){
            b=BitmapFactory.decodeFile(f.getPath());
            if(b!=null){cache.put(key,b);f.setLastModified(System.currentTimeMillis());}
        }
        return b;
    }
    Bitmap keep(String key,Bitmap b){
        if(b==null)return null;
        cache.put(key,b);
        try{
            File tmp=File.createTempFile("new",".part",dir);
            try{
                try(FileOutputStream out=new FileOutputStream(tmp)){if(!b.compress(Bitmap.CompressFormat.JPEG,88,out))return b;}
                tmp.renameTo(location(key));
            }finally{tmp.delete();}
        }catch(Exception ignored){}
        return b;
    }
    void trim(){
        File[] files=dir.listFiles((folder,n)->n.endsWith(".jpg"));
        if(files==null)return;
        Arrays.sort(files,Comparator.comparingLong(File::lastModified).reversed());
        long total=0;
        for(File f:files)if((total+=f.length())>64L*1024*1024)f.delete();
    }
    Bitmap poster(Disk disk,Title t,boolean series,String title,boolean web){
        Bitmap b=local(disk,t,series,t.title);
        if(b!=null)return b;
        if(!web)return null;
        String q=Title.lookup(title);
        if(q.isEmpty())return null;
        String key="catalog/"+(series?"series":"movie")+"/top/search="+Uri.encode(q)+".json";
        String id=key+"@"+title;
        b=known(id);if(b!=null)return b;
        if(misses.contains(id))return null;
        try{
            byte[] data=get("https://v3-cinemeta.strem.io/"+key,2100000);
            JSONArray a=new JSONObject(new String(data,"UTF-8")).getJSONArray("metas");
            JSONObject best=null;int score=0;
            for(int i=0;i<a.length();i++){
                JSONObject obj=a.getJSONObject(i);
                int s=Title.confidence(q,obj.optString("name"));
                if(s==0)continue;
                String year=obj.optString("releaseInfo");
                if(year.length()>=4&&title.contains(year.substring(0,4)))s+=10;
                if(s>score){best=obj;score=s;}
            }
            if(best!=null){
                String imdb=best.optString("imdb_id",best.optString("id"));
                String[] urls={best.optString("poster"),imdb.matches("tt[0-9]+")?"https://images.metahub.space/poster/medium/"+imdb+"/img":""};
                for(String u:urls)if(u.startsWith("https://"))try{
                    b=decode(get(u,6500000));if(b!=null)return keep(id,b);
                }catch(Exception ignored){}
            }
        }catch(Exception ignored){}
        misses.add(id);return null;
    }
    static final class Reader extends android.media.MediaDataSource {
        final jcifs.smb.SmbRandomAccessFile file;
        final long length,until=android.os.SystemClock.elapsedRealtime()+14000;
        long left=14L*1024*1024;
        Reader(jcifs.smb.SmbRandomAccessFile f)throws IOException{file=f;length=f.length();}
        @Override public long getSize(){return length;}
        @Override public synchronized int readAt(long at,byte[] out,int start,int n)throws IOException{
            if(n==0)return 0;
            if(at<0||at>=length||left<=0||android.os.SystemClock.elapsedRealtime()>until)return -1;
            file.seek(at);int count=file.read(out,start,(int)Math.min(n,Math.min(length-at,left)));
            if(count<=0)return -1;
            left-=count;return count;
        }
        @Override public void close(){}
    }
    Bitmap thumbnail(Disk disk,Title t){
        String id="still/"+t.path;
        Bitmap old=known(id);if(old!=null)return old;
        if(misses.contains(id))return null;
        try(jcifs.smb.SmbFile handle=disk.file(t.path);jcifs.smb.SmbRandomAccessFile f=handle.openRandomAccess("r")){
            android.media.MediaMetadataRetriever r=new android.media.MediaMetadataRetriever();
            try{
                r.setDataSource(new Reader(f));
                byte[] pic=r.getEmbeddedPicture();
                if(pic!=null&&pic.length<9000000){Bitmap b=decode(pic);if(b!=null)return keep(id,b);}
                if(android.os.Build.VERSION.SDK_INT>=27){
                    for(long time:new long[]{60000000L,10000000L,-1L}){
                        Bitmap b=r.getScaledFrameAtTime(time,android.media.MediaMetadataRetriever.OPTION_CLOSEST_SYNC,720,480);
                        if(b==null)continue;
                        for(int x=1;x<6;x++)for(int y=1;y<5;y++){
                            int c=b.getPixel(x*b.getWidth()/6,y*b.getHeight()/5);
                            if(Color.red(c)+Color.green(c)+Color.blue(c)>70)return keep(id,b);
                        }
                    }
                }
            }finally{r.release();}
        }catch(Exception ignored){}
        misses.add(id);
        return null;
    }
}