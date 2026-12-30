package casa.ali.cinema;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;
import static org.junit.Assert.*;
import android.widget.GridView;
import android.view.View;
import android.view.ViewGroup;
@RunWith(RobolectricTestRunner.class)
@Config(sdk=33,qualifiers="w960dp-h540dp-land-mdpi")
public class TelevisionTest {
  int measured(GridView grid){
    grid.measure(View.MeasureSpec.makeMeasureSpec(740,View.MeasureSpec.EXACTLY),View.MeasureSpec.makeMeasureSpec(408,View.MeasureSpec.EXACTLY));
    return grid.getNumColumns();
  }
  GridView find(View v){
    if(v instanceof GridView)return (GridView)v;
    if(v instanceof ViewGroup){
      ViewGroup group=(ViewGroup)v;
      for(int i=0;i<group.getChildCount();i++){
        GridView g=find(group.getChildAt(i));if(g!=null)return g;
      }
    }
    return null;
  }
  @Test public void filmsFirstAndSeriesGrouped()throws Exception{
    try(var ctl=Robolectric.buildActivity(Cinema.class).setup()){
      Cinema a=ctl.get();a.user="fixture";a.disk=new Disk("fixture","fixture");
      for(int i=0;i<13;i++)a.disk.videos.add(new Title("ali-videos/Film "+i+".mp4"));
      a.disk.videos.add(new Title("Show/S01E01.mkv"));a.disk.videos.add(new Title("Show/S02E02.mkv"));
      a.home();
      assertEquals(1,a.section);
      GridView grid=find(a.root);assertNotNull(grid);
      assertEquals(13,grid.getCount());assertEquals(5,measured(grid));
      assertFalse(a.list.get(0).series);
      a.prefs.edit().putInt("columns",7).commit();a.jump(2);
      grid=find(a.root);assertEquals(7,measured(grid));assertEquals(1,grid.getCount());
      assertTrue(a.list.get(0).series);assertEquals(2,a.list.get(0).items.size());
      a.onBackPressed();assertEquals(1,a.section);
    }
  }
}