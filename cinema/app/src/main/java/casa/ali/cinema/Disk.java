package casa.ali.cinema;
import java.io.*;
import java.util.*;
import android.net.Uri;
import androidx.media3.common.C;
import androidx.media3.datasource.*;
import jcifs.*;
import jcifs.config.PropertyConfiguration;
import jcifs.context.BaseContext;
import jcifs.smb.*;

final class Disk {
    final CIFSContext ctx;
    final String root="smb://192.168.88.1/Usb/";
    final ArrayList<Title> videos=new ArrayList<>();
    final Map<String,String> images=new HashMap<>();
    int skipped;
    Disk(String user,String pass) throws Exception {
        Properties p=new Properties();
        p.setProperty("jcifs.smb.client.minVersion","SMB202");
        p.setProperty("jcifs.smb.client.maxVersion","SMB210");
        p.setProperty("jcifs.smb.client.connTimeout","7000");
        p.setProperty("jcifs.smb.client.responseTimeout","18000");
        ctx=new BaseContext(new PropertyConfiguration(p)).withCredentials(new NtlmPasswordAuthenticator("",user,pass));
    }
    void close(){try{ctx.close();}catch(Exception ignored){}}
    SmbFile file(String path)throws IOException{return new SmbFile(root+path,ctx);}
    void scan(String prefix,int depth)throws IOException{
        if(depth>14||Thread.currentThread().isInterrupted()){skipped++;return;}
        ArrayList<String> dirs=new ArrayList<>();
        try(SmbFile dir=file(prefix)){
            for(SmbFile f:dir.listFiles()){
                try(SmbFile item=f){
                    String n=item.getName();
                    if(!Title.visible(n))continue;
                    String path=prefix+n;
                    String lower=path.toLowerCase(Locale.ROOT);
                    if(n.endsWith("/")||item.isDirectory())dirs.add(path.endsWith("/")?path:path+"/");
                    else if(Title.eligible(path)&&lower.matches(".*\\.(mkv|mp4|avi|m4v|mov|webm|ts|m2ts|mpg|mpeg|3gp)$")) videos.add(new Title(path));
                    else if(lower.matches(".*\\.(jpe?g|png|webp)$")) images.put(lower.substring(0,lower.lastIndexOf('.')),path);
                }catch(Exception e){skipped++;}
            }
        }
        for(String s:dirs)try{scan(s,depth+1);}catch(IOException e){skipped++;}
    }
    InputStream art(String path)throws IOException{return file(path).getInputStream();}
    BaseDataSource source(String name){
        return new BaseDataSource(true){
            SmbFile handle;
            SmbRandomAccessFile stream;
            Uri uri;
            long left;
            boolean started;
            @Override public long open(DataSpec d)throws IOException{
                transferInitializing(d);
                uri=d.uri;
                handle=file(name);
                stream=handle.openRandomAccess("r");
                long size=stream.length();
                if(d.position>size)throw new EOFException();
                stream.seek(d.position);
                left=size-d.position;
                if(d.length!=C.LENGTH_UNSET)left=Math.min(left,d.length);
                started=true;
                transferStarted(d);
                return left;
            }
            @Override public Uri getUri(){return uri;}
            @Override public int read(byte[] a,int offset,int len)throws IOException{
                if(len==0)return 0;
                if(left<=0)return C.RESULT_END_OF_INPUT;
                int n=stream.read(a,offset,(int)Math.min(left,len));
                if(n<=0)return C.RESULT_END_OF_INPUT;
                left-=n; bytesTransferred(n); return n;
            }
            @Override public void close()throws IOException{
                try{if(stream!=null)stream.close();}
                finally{
                    stream=null; uri=null;
                    if(handle!=null)handle.close();
                    handle=null;
                    if(started){started=false;transferEnded();}
                }
            }
        };
    }
}