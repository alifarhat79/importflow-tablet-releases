package casa.ali.cinema;
import java.util.*;
import java.util.regex.*;

final class Title {
    static final Pattern episode=Pattern.compile("(?i)(?:^|[\\s._\\-\\[(])(?:[st](\\d{1,2})[ ._-]*[ex](\\d{1,3})|(\\d{1,2})x(\\d{1,3})|(?:ep(?:isod(?:io|e))?|e|cap(?:itulo)?)[ ._-]*(\\d{1,3}))(?=$|\\D)");
    static final Pattern seasonDir=Pattern.compile("(?i)^(?:temporada|season|s|t)[ ._-]*(\\d{1,2})$");
    static String clean(String s) {
        String a=s.replaceAll("[._]+"," ").replaceAll("(?i)\\b(480p|720p|1080[ip]|2160p|4k|hdr10|bluray|brrip|web[ -]?(?:rip|dl)|hdtv|x26[45]|hevc)\\b.*","").replaceAll("\\s+"," ").replaceAll("[\\s\\[(-]+$","").trim();
        return a.isEmpty()?s:a;
    }
    static String norm(String s){return java.text.Normalizer.normalize(s,java.text.Normalizer.Form.NFD).toLowerCase(Locale.ROOT).replaceAll("[^\\p{L}\\p{N}]","");}
    final String path,title,dir,seriesRoot;
    final boolean show;
    int season=1,number=0;
    static boolean visible(String n){
        String name=n.endsWith("/")?n.substring(0,n.length()-1):n;
        return !name.isEmpty()&&!name.startsWith(".")&&!name.startsWith("$")&&
            !name.equalsIgnoreCase("System Volume Information")&&!name.equalsIgnoreCase("RECYCLER")&&
            !name.equalsIgnoreCase("lost+found");
    }
    static boolean eligible(String p){
        int i=p.indexOf('/');
        return i>0&&visible(p.substring(0,i))&&p.lastIndexOf('.')>p.lastIndexOf('/')+1;
    }
    static final Pattern bare=Pattern.compile("(?:^|[ ._\\-\\[])(\\d{1,3})(?=$|[ ._\\-\\]])");
    Title(String p) {
        if(!eligible(p))throw new IllegalArgumentException("Archivo fuera del catálogo");
        path=p;
        int slash=p.lastIndexOf('/');
        dir=p.substring(0,slash+1);
        String top=p.substring(0,p.indexOf('/'));
        String file=p.substring(slash+1,p.lastIndexOf('.'));
        show=!top.equalsIgnoreCase("ali-videos");
        seriesRoot=top+"/";
        title=show?top:clean(file);
        if(!show)return;
        String[] folders=dir.split("/");
        for(int i=1;i<folders.length;i++){
            Matcher sm=seasonDir.matcher(folders[i]);
            if(sm.matches())season=Integer.parseInt(sm.group(1));
        }
        Matcher m=episode.matcher(file);
        if(m.find()){
            if(m.group(1)!=null){season=Integer.parseInt(m.group(1));number=Integer.parseInt(m.group(2));}
            else if(m.group(3)!=null){season=Integer.parseInt(m.group(3));number=Integer.parseInt(m.group(4));}
            else number=Integer.parseInt(m.group(5));
        }else{
            Matcher n=bare.matcher(file);
            if(n.find())number=Integer.parseInt(n.group(1));
        }
    }
    String label(){return String.format(Locale.ROOT,"T%02d  ·  %s%s",season,number>0?String.format(Locale.ROOT,"E%02d   ",number):"",path.substring(path.lastIndexOf('/')+1));}
    static String lookup(String name){
        String text=clean(name).replaceAll("(?i)\\[(?:www\\.|https?://)[^\\]]*\\]"," ")
            .replaceAll("(?i)\\b(?:web[ -]?dl|b[dr]rip|blu[ -]?ray|remux|webrip|dvdrip|hdrip|x26[45]|h[ .]?26[45]|aac|ac3|dts|dual audio|dublado|legendado|latino|castellano|multi audio)\\b.*","")
            .replaceAll("(?i)\\s+[\\[(]?(?:19|20)\\d{2}[\\])]?([\\s\\-].*)?$","")
            .replaceAll("^[\\s.-]+|[\\s\\[(-]+$","").replaceAll("\\s+"," ").trim();
        return text.isEmpty()?name:text;
    }
    static int confidence(String q,String candidate){
        String a=norm(q),b=norm(candidate);
        if(a.isEmpty()||b.isEmpty())return 0;
        if(a.equals(b))return 100;
        if(Math.min(a.length(),b.length())>=6&&(a.startsWith(b)||b.startsWith(a))
            &&Math.min(a.length(),b.length())*4>=Math.max(a.length(),b.length())*3)return 78;
        return 0;
    }
    String query(){String q=title.replaceFirst("\\s*[\\[(]?(?:19|20)\\d{2}[\\])]?$","").trim();return q.isEmpty()?title:q;}
    String key(){return show?"S/"+seriesRoot:"M/"+path;}
}