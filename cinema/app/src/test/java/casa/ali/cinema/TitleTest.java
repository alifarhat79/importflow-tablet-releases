package casa.ali.cinema;
import org.junit.Test;
import static org.junit.Assert.*;
public class TitleTest {
 @Test public void peliculas(){
   Title a=new Title("ali-videos/Luna (2021).1080p.mkv");
   assertFalse(a.show);assertEquals("Luna",a.query());
   assertFalse(new Title("ALI-VIDEOS/Series/Temporada 1/Mar.S01E02.mp4").show);
   assertFalse(new Title("ali-videos/01.mkv").show);
   assertNotEquals(a.key(),new Title("ali-videos/HD/Luna (2021).1080p.mkv").key());
 }
 @Test public void series(){
   for(String root:new String[]{"Films","caxeiro","i kill you","RadioActive","Reborn Rookie","Villains","yatim"}){
       Title a=new Title(root+"/Inicio.mp4");
       Title b=new Title(root+"/Temporada 3/HD/02.mp4");
       Title c=new Title(root+"/sub/Historia.S02E09.mkv");
       assertTrue(a.show);assertEquals(root,a.title);
       assertEquals(a.key(),b.key());assertEquals(a.key(),c.key());
       assertEquals(3,b.season);assertEquals(2,b.number);
       assertEquals(2,c.season);assertEquals(9,c.number);
   }
   assertNotEquals(new Title("Mar-1/01.mp4").key(),new Title("Mar 1/01.mp4").key());
   assertEquals(4,new Title("Norte/Mar.1x04.mp4").number);
 }
 @Test public void omitir(){
   for(String path:new String[]{"$RECYCLE.BIN/01.mp4","System Volume Information/a.mkv",".cache/x.mp4","solo.mp4"})
     assertFalse(Title.eligible(path));
 }
 @Test public void caratulas(){
    assertEquals("Interstellar",Title.lookup("Interstellar.2014.1080p.BluRay"));
    assertEquals("Dune",Title.lookup("Dune (2021) WEB-DL"));
    assertEquals("1917",Title.lookup("1917 (2019)"));
    assertEquals(100,Title.confidence("Órbita","Orbita"));
    assertEquals(0,Title.confidence("Up","Upgrade"));
 }
}