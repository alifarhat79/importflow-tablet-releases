package casa.ali.cinema;
import android.app.*;
import android.content.*;
import android.graphics.*;
import android.graphics.drawable.*;
import android.net.Uri;
import android.os.*;
import android.view.*;
import android.widget.*;
import android.security.keystore.*;
import android.text.InputType;
import android.text.TextUtils;
import android.util.Base64;
import java.util.*;
import java.util.concurrent.*;
import java.security.KeyStore;
import javax.crypto.*;
import javax.crypto.spec.GCMParameterSpec;
import androidx.media3.common.*;
import androidx.media3.exoplayer.ExoPlayer;
import androidx.media3.exoplayer.source.ProgressiveMediaSource;
import androidx.media3.ui.PlayerView;

public class Cinema extends Activity {
    static final int GOLD=0xffb59aff,WHITE=0xfff5f7ff,GRAY=0xffa6b9cb,NAVY=0xff0c0c10,PANEL=0xff1a1921;
    final ExecutorService files=Executors.newSingleThreadExecutor(),art=Executors.newFixedThreadPool(3);
    final ExecutorService stills=Executors.newSingleThreadExecutor();
    final Covers covers=new Covers();
    final Handler main=new Handler(Looper.getMainLooper());
    SharedPreferences prefs;
    Disk disk;
    String user,secret;
    boolean web,shows;
    volatile int epoch;
    int selected;
    LinearLayout root;
    ExoPlayer player;
    PlayerView surface;
    Title now;
    Group current;
    String screen;
    final ArrayList<Group> list=new ArrayList<>();
    static class Group{
        String title;
        boolean series;
        ArrayList<Title> items=new ArrayList<>();
        Group(String t,boolean s){title=t;series=s;}
    }
    int px(int n){return Math.round(n*getResources().getDisplayMetrics().density);}
    GradientDrawable box(int color,int radius){
        GradientDrawable g=new GradientDrawable(); g.setColor(color);g.setCornerRadius(px(radius));return g;
    }
    TextView text(String s,int size,int color){
        TextView t=new TextView(this); t.setText(s);t.setTextColor(color);t.setTextSize(size);t.setGravity(Gravity.CENTER_VERTICAL);
        t.setIncludeFontPadding(false);return t;
    }
    LinearLayout line(boolean column){
        LinearLayout l=new LinearLayout(this);l.setOrientation(column?LinearLayout.VERTICAL:LinearLayout.HORIZONTAL);return l;
    }
    void gap(LinearLayout l,int n){l.addView(new View(this),px(n),px(n));}
    TextView action(LinearLayout l,String s,Runnable click){
        TextView t=text(s,15,WHITE);
        t.setTypeface(Typeface.DEFAULT_BOLD);
        t.setPadding(px(15),px(10),px(15),px(10));
        t.setFocusable(true);t.setClickable(true);
        t.setBackground(box(PANEL,9));
        t.setOnFocusChangeListener((v,f)->{
            t.setTextColor(f?NAVY:WHITE);t.setBackground(box(f?GOLD:PANEL,9));
        });
        t.setOnClickListener(v->click.run());
        l.addView(t);return t;
    }
    void page(String key){
        screen=key;epoch++;
        root=line(true);
        root.setPadding(px(36),px(23),px(36),px(22));
        root.setBackground(new GradientDrawable(GradientDrawable.Orientation.TL_BR,new int[]{0xff111016,NAVY,0xff0c0c10}));
        setContentView(root);
    }
    void label(String s){
        TextView b=text(s,14,GOLD); b.setLetterSpacing(.14f);b.setTypeface(Typeface.DEFAULT_BOLD);root.addView(b);gap(root,10);
    }
    void toast(String s){Toast.makeText(this,s,Toast.LENGTH_LONG).show();}
    String vault(String input,boolean save)throws Exception{
        KeyStore ks=KeyStore.getInstance("AndroidKeyStore");ks.load(null);
        if(!ks.containsAlias("cinema-key")){
            KeyGenerator k=KeyGenerator.getInstance("AES","AndroidKeyStore");
            k.init(new KeyGenParameterSpec.Builder("cinema-key",KeyProperties.PURPOSE_ENCRYPT|KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes("GCM").setEncryptionPaddings("NoPadding").build());
            k.generateKey();
        }
        java.security.Key k=ks.getKey("cinema-key",null);
        Cipher c=Cipher.getInstance("AES/GCM/NoPadding");
        if(save){
            c.init(Cipher.ENCRYPT_MODE,k);
            return Base64.encodeToString(c.getIV(),2)+"."+Base64.encodeToString(c.doFinal(input.getBytes("UTF-8")),2);
        }
        String[] a=input.split("\\.");
        c.init(Cipher.DECRYPT_MODE,k,new GCMParameterSpec(128,Base64.decode(a[0],2)));
        return new String(c.doFinal(Base64.decode(a[1],2)),"UTF-8");
    }
    @Override protected void onCreate(Bundle state){
        super.onCreate(state);covers.init(getCacheDir());files.execute(covers::trim);
        prefs=getSharedPreferences("cinema",MODE_PRIVATE);
        web=prefs.getBoolean("web",false);
        user=prefs.getString("user","");shows=prefs.getBoolean("shows",false);
        try{secret=vault(prefs.getString("saved",""),false);}catch(Exception e){secret=null;}
        if(secret==null&&!prefs.getBoolean("manual",false)){
            try(java.io.InputStream in=getAssets().open("home.json")){
                java.io.ByteArrayOutputStream data=new java.io.ByteArrayOutputStream();
                byte[] buf=new byte[1024];int n;
                while((n=in.read(buf))!=-1){if(data.size()+n>16384)throw new java.io.IOException();data.write(buf,0,n);}
                org.json.JSONObject o=new org.json.JSONObject(data.toString("UTF-8"));
                String u=o.getString("user"),p=o.getString("password");
                if(!u.trim().isEmpty()&&!p.isEmpty()){user=u;secret=p;}
            }catch(Exception ignored){}
        }
        if(secret==null)login("");else scan(false);
    }
    void login(String error){
        page("login");
        ScrollView scroll=new ScrollView(this);LinearLayout form=line(true);
        scroll.addView(form);root.addView(scroll);
        form.addView(text("ALI   /   CINEMA",20,GOLD));gap(form,12);
        form.addView(text("Tu videoteca en casa",29,WHITE));gap(form,6);
        form.addView(text("MikroTik    ·    192.168.88.1    /    Usb     ·     Solo lectura",15,GRAY));
        if(!error.isEmpty())form.addView(text(error,14,GOLD));
        EditText account=new EditText(this); account.setSingleLine();account.setText(user);account.setHint("Usuario SMB");
        EditText pass=new EditText(this);pass.setSingleLine();pass.setHint("Contraseña del disco");pass.setSaveEnabled(false);
        pass.setInputType(InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_VARIATION_PASSWORD);
        form.addView(account,px(410),px(48));form.addView(pass,px(410),px(48));
        CheckBox remember=new CheckBox(this);remember.setText("Recordar en esta TV con cifrado");remember.setChecked(true);form.addView(remember);
        CheckBox online=new CheckBox(this);online.setText("Buscar pósteres en Cinemeta si faltan en el SSD");online.setChecked(web);form.addView(online);
        form.addView(text("Al activarlo se enviarán títulos y categoría a Cinemeta. Las imágenes se descargan de Internet.",13,GRAY));gap(form,10);
        action(form,"Conectar al disco  ›",()->{
            user=account.getText().toString().trim();secret=pass.getText().toString();
            if(user.isEmpty()||secret.isEmpty()){toast("Completa los dos campos");return;}
            web=online.isChecked();if(web)prefs.edit().putBoolean("posterDecision",true).apply();
            prefs.edit().putBoolean("manual",true).remove("saved").putBoolean("web",web).putString("user",user).apply();
            scan(remember.isChecked());
        });
        if(user.isEmpty())account.requestFocus();else pass.requestFocus();
    }
    void scan(boolean save){
        page("scan");int stamp=epoch;
        root.setGravity(Gravity.CENTER);label("ALI   /   CINEMA");root.addView(new ProgressBar(this));
        gap(root,12);root.addView(text("Leyendo las carpetas de tu SSD…",19,WHITE));
        String u=user,p=secret;
        Disk prev=disk;disk=null;
        files.execute(()->{
            if(prev!=null)prev.close();
            Disk d=null;
            try{
                d=new Disk(u,p);d.scan("",0);Disk ready=d;
                main.post(()->{
                    if(isDestroyed()||stamp!=epoch){new Thread(ready::close).start();return;}
                    disk=ready;
                    if(save)try{prefs.edit().putString("saved",vault(p,true)).apply();}catch(Exception e){toast("No se pudo guardar la clave. Sesión temporal.");}
                    if(ready.skipped>0)toast("No se pudieron leer "+ready.skipped+" elementos");
                    selected=0;covers.misses.clear();home();if(!prefs.contains("posterDecision"))posterOptions();
                });
            }catch(Exception e){
                if(d!=null)d.close();
                main.post(()->{if(stamp==epoch&&!isDestroyed())login("Revisa la red y la cuenta SMB. "+e.getClass().getSimpleName());});
            }
        });
    }
    int section=1;
    String query="";
    void posterOptions(){
        new AlertDialog.Builder(this).setTitle("Pósteres de películas y series")
          .setMessage("Primero se buscan las imágenes del SSD. Si faltan, ¿quieres enviar el título y la categoría a Cinemeta para buscar la carátula? Si no hay coincidencia, intentaremos mostrar una foto del vídeo.")
          .setPositiveButton("Activar Internet",(a,b)->artMode(true))
          .setNegativeButton("Solo SSD",(a,b)->artMode(false)).show();
    }
    void artMode(boolean enabled){
        web=enabled;covers.misses.clear();prefs.edit().putBoolean("web",web).putBoolean("posterDecision",true).apply();home();
    }
    void posterTitle(Group g){
        Title t=g.items.get(0);String key="lookup/"+t.key();
        EditText edit=new EditText(this);edit.setSingleLine();edit.setText(prefs.getString(key,Title.lookup(t.title)));
        new AlertDialog.Builder(this).setTitle("Buscar póster por título").setView(edit)
            .setMessage("Escribe el título original. Las imágenes del SSD tienen prioridad.")
            .setPositiveButton("Buscar",(a,b)->{
                String q=edit.getText().toString().trim();
                if(q.isEmpty())prefs.edit().remove(key).apply();else prefs.edit().putString(key,q).apply();
                covers.misses.clear();details(g);
            }).setNegativeButton("Cancelar",null).show();
    }
    void jump(int n){section=n;selected=0;home();}
    boolean fav(Group g){return prefs.getBoolean("fav/"+g.items.get(0).key(),false);}
    void toggle(Group g){prefs.edit().putBoolean("fav/"+g.items.get(0).key(),!fav(g)).apply();toast(fav(g)?"Añadido a Mi lista":"Quitado de Mi lista");}
    void launch(String pkg){
        try{
            Intent intent=getPackageManager().getLeanbackLaunchIntentForPackage(pkg);
            if(intent==null)intent=getPackageManager().getLaunchIntentForPackage(pkg);
            if(intent!=null){startActivity(intent);return;}
        }catch(Exception ignored){}
        toast("Aplicación no disponible en esta TV");
    }
    void search(){
        EditText e=new EditText(this);e.setSingleLine();e.setText(query);e.setHint("Película o serie");
        new AlertDialog.Builder(this).setTitle("Buscar en el SSD").setView(e)
          .setPositiveButton("Buscar",(dlg,w)->{query=e.getText().toString().trim();jump(5);})
          .setNegativeButton("Cancelar",null).show();
    }
    void nav(LinearLayout side,String name,int index,Runnable click){
        TextView v=action(side,name,click);v.setTextSize(13);v.setPadding(px(10),px(10),px(5),px(10));
        v.setLayoutParams(new LinearLayout.LayoutParams(-1,-2));
        v.setTextColor(index==section?GOLD:GRAY);v.setBackground(box(index==section?0xff282239:0x00000000,9));
        v.setOnFocusChangeListener((a,f)->{
            v.setTextColor(f?NAVY:index==section?GOLD:GRAY);
            v.setBackground(box(f?GOLD:index==section?0xff282239:0x00000000,9));
        });
        gap(side,4);
    }
    void home(){
        page("home");current=null;
        Map<String,Group> groups=new LinkedHashMap<>();
        for(Title t:disk.videos){
            String key=t.key();
            Group g=groups.get(key);
            if(g==null){g=new Group(t.title,t.show);groups.put(key,g);}
            g.items.add(t);
        }
        list.clear();int series=0;
        for(Group g:groups.values()){
            if(g.series)series++;
            boolean resume=false;
            for(Title t:g.items)if(prefs.getLong("at/"+t.path,0)>0)resume=true;
            if(section==0||section==1&&!g.series||section==2&&g.series||section==3&&resume||section==4&&fav(g)||section==5&&Title.norm(g.title).contains(Title.norm(query)))list.add(g);
            g.items.sort(Comparator.comparingInt((Title t)->t.season).thenComparingInt(t->t.number).thenComparing(t->t.path,String.CASE_INSENSITIVE_ORDER));
        }
        list.sort(Comparator.comparing(g->g.title,String.CASE_INSENSITIVE_ORDER));
        int width=getResources().getConfiguration().screenWidthDp;
        LinearLayout frame=line(false);frame.setBackgroundColor(NAVY);
        ScrollView rail=new ScrollView(this);LinearLayout side=line(true);rail.addView(side);
        rail.setBackgroundColor(0xff111116);rail.setVerticalScrollBarEnabled(false);
        side.setPadding(px(10),px(18),px(10),px(12));
        LinearLayout logo=line(false);side.addView(logo);gap(logo,9);
        for(String part:new String[]{"ALI"," TV •"}){TextView v=text(part,22,part.equals("ALI")?WHITE:GOLD);v.setTypeface(Typeface.DEFAULT_BOLD);logo.addView(v);}
        gap(side,19);side.addView(text("   E X P L O R A R",10,GRAY));gap(side,10);
        nav(side,"⌂    Destacados",0,()->jump(0));
        nav(side,"▷    Continuar",3,()->jump(3));
        nav(side,"☆    Mi lista",4,()->jump(4));nav(side,"⌕    Buscar",5,this::search);
        nav(side,"▥    Pósteres",8,this::posterOptions);gap(side,6);nav(side,"↻    Actualizar",6,()->scan(false));
        nav(side,"○    Cuenta",7,()->{prefs.edit().putBoolean("manual",true).remove("saved").apply();secret=null;Disk old=disk;disk=null;files.execute(old::close);login("");});
        frame.addView(rail,px(Math.max(140,width*17/100)),-1);
        root=line(true);root.setPadding(px(25),px(15),px(22),px(12));
        frame.addView(root,new LinearLayout.LayoutParams(0,-1,1));setContentView(frame);
        LinearLayout bar=line(false);bar.setGravity(Gravity.CENTER_VERTICAL);root.addView(bar);
        TextView movies=action(bar,"Películas",()->jump(1));gap(bar,9);
        TextView seriesButton=action(bar,"Series",()->jump(2));gap(bar,10);
        for(TextView tab:new TextView[]{movies,seriesButton}){
            boolean on=tab==movies?section==1:section==2;
            tab.setTextColor(on?GOLD:GRAY);tab.setBackground(box(on?0xff30244a:PANEL,9));
            tab.setOnFocusChangeListener((a,f)->{tab.setTextColor(f?NAVY:on?GOLD:GRAY);tab.setBackground(box(f?GOLD:on?0xff30244a:PANEL,9));});
        }
        bar.addView(new View(this),new LinearLayout.LayoutParams(0,1,1));
        int cols=prefs.getInt("columns",width>=1150?6:5);
        TextView size=action(bar,cols+" columnas",()->{prefs.edit().putInt("columns",cols>=7?4:cols+1).apply();home();});
        size.setTextSize(13);gap(bar,8);
        TextView posters=action(bar,web?"Pósteres · Online":"Pósteres · SSD",this::posterOptions);posters.setTextSize(13);
        gap(root,14);
        if(section==0){
            root.addView(text("Tus aplicaciones",12,WHITE));gap(root,8);
            LinearLayout apps=line(false);root.addView(apps);
            String[] names={"NETFLIX","Disney+","YouTube","prime video","Max","Mi lista  →"};
            String[] packages={"com.netflix.ninja","com.disney.disneyplus","com.google.android.youtube.tv","com.amazon.amazonvideo.livingroom","com.wbd.stream"};
            int[] colors={0xfff44554,WHITE,WHITE,0xff58b7ff,WHITE,GOLD};
            for(int k=0;k<names.length;k++){
                int j=k;if(j>0)gap(apps,8);
                TextView app=action(apps,names[j],()->{if(j==5)jump(4);else launch(packages[j]);});
                app.setLayoutParams(new LinearLayout.LayoutParams(0,px(52),1));app.setGravity(Gravity.CENTER);
                app.setPadding(0,0,0,0);app.setTextSize(13);app.setTextColor(colors[j]);
                app.setOnFocusChangeListener((v,f)->{app.setBackground(box(f?GOLD:PANEL,9));app.setTextColor(f?NAVY:colors[j]);});
            }
            gap(root,17);
        }
        if(list.isEmpty()){
            root.addView(text("No hay títulos en esta sección.",20,WHITE));gap(root,14);
            action(root,"Actualizar biblioteca",()->scan(false)).requestFocus();return;
        }
        selected=Math.max(0,Math.min(selected,list.size()-1));
        if(section==0){
            Group g=list.get(selected);Title t=g.items.get(0);
            FrameLayout stage=new FrameLayout(this);stage.setBackground(box(PANEL,14));stage.setClipToOutline(true);
            root.addView(stage,new LinearLayout.LayoutParams(-1,0,1));
            ImageView scene=new ImageView(this);scene.setScaleType(ImageView.ScaleType.CENTER_CROP);
            stage.addView(scene,new FrameLayout.LayoutParams(px(width*57/100),-1,Gravity.END));
            View shade=new View(this);shade.setBackground(new GradientDrawable(GradientDrawable.Orientation.LEFT_RIGHT,
                new int[]{0xff101016,0xff101016,0xed101016,0x56101016,0x14101016}));
            stage.addView(shade,-1,-1);
            LinearLayout copy=line(true);copy.setGravity(Gravity.CENTER_VERTICAL);copy.setPadding(px(26),0,px(12),0);
            stage.addView(copy,px(width*58/100),-1);
            TextView over=text("●   DESTACADO DE HOY",11,GOLD);over.setLetterSpacing(.14f);copy.addView(over);gap(copy,12);
            TextView title=text(g.title,36,WHITE);title.setTypeface(Typeface.DEFAULT_BOLD);title.setMaxLines(2);title.setEllipsize(TextUtils.TruncateAt.END);copy.addView(title);
            gap(copy,12);copy.addView(text(g.series?"Serie    •    "+g.items.size()+" episodios":"Película    •    ali-videos    •    "+t.path.substring(t.path.lastIndexOf('.')+1).toUpperCase(Locale.ROOT),14,GRAY));
            gap(copy,24);LinearLayout controls=line(false);copy.addView(controls);
            TextView start=action(controls,g.series?"▶   Episodios":"▶   Ver ahora",()->{current=g;if(g.series)details(g);else play(t);});
            gap(controls,8);action(controls,"Más información",()->details(g));gap(controls,8);
            TextView star=action(controls,fav(g)?"★":"☆",()->{});star.setOnClickListener(v->{toggle(g);star.setText(fav(g)?"★":"☆");});
            TextView next=action(line(false),"›",()->{selected=(selected+1)%list.size();home();});
            ((ViewGroup)next.getParent()).removeView(next);
            FrameLayout.LayoutParams pos=new FrameLayout.LayoutParams(-2,-2,Gravity.END|Gravity.CENTER_VERTICAL);pos.rightMargin=px(12);stage.addView(next,pos);
            gap(copy,16);copy.addView(text("━━    •    •    •        "+(selected+1)+" / "+list.size(),12,GOLD));start.requestFocus();
            int stamp=epoch;Disk d=disk;boolean online=web;
            art.execute(()->{Bitmap b=covers.backdrop(d,t,g.series,g.title,online);main.post(()->{if(epoch==stamp)scene.setImageBitmap(b);});});
            return;
        }
        String[] names={"Inicio","Películas","Series","Continuar viendo","Mi lista","Resultados"};
        root.addView(text(names[section]+"   ·   "+list.size(),22,WHITE));gap(root,10);
        Runnable refresh=()->{};
        GridView grid=new GridView(this);
        grid.setStretchMode(GridView.STRETCH_COLUMN_WIDTH);grid.setVerticalScrollBarEnabled(false);grid.setFocusable(true);movies.setId(View.generateViewId());seriesButton.setId(View.generateViewId());grid.setNextFocusUpId((section==2?seriesButton:movies).getId());
        grid.setNumColumns(cols);grid.setHorizontalSpacing(px(10));grid.setVerticalSpacing(px(9));
        grid.setSelector(new ColorDrawable(Color.TRANSPARENT));grid.setClipToPadding(false);grid.setPadding(0,px(6),0,px(8));
        root.addView(grid,new LinearLayout.LayoutParams(-1,0,1));
        grid.setAdapter(new BaseAdapter(){
            public int getCount(){return list.size();}
            public Object getItem(int i){return list.get(i);}
            public long getItemId(int i){return i;}
            public View getView(int i,View v,ViewGroup parent){
                Group g=list.get(i);
                LinearLayout cell=line(true);cell.setPadding(px(5),px(5),px(5),px(6));
                android.graphics.drawable.StateListDrawable colors=new android.graphics.drawable.StateListDrawable();
                GradientDrawable ring=box(0xff392c54,10);ring.setStroke(px(3),GOLD);
                colors.addState(new int[]{android.R.attr.state_selected},ring);colors.addState(new int[]{},box(PANEL,10));cell.setBackground(colors);
                int usable=parent.getWidth()>0?parent.getWidth():px(width-Math.max(140,width*17/100)-47);
                cover(cell,g,Math.max(px(80),((usable-px(10)*(cols-1))/cols-px(10))*3/2));
                gap(cell,6);
                TextView cap=text(g.title,cols>=6?12:14,WHITE);cap.setSingleLine();cap.setEllipsize(TextUtils.TruncateAt.END);cell.addView(cap);
                Title t=g.items.get(0);
                cell.addView(text(g.series?g.items.size()+(g.items.size()==1?" episodio":" episodios"):prefs.getLong("at/"+t.path,0)>0?"Continuar viendo":"Película",12,GRAY));
                return cell;
            }
        });
        grid.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener(){
            public void onItemSelected(AdapterView<?> p,View v,int i,long id){
                if(i>=0&&i<list.size()&&selected!=i&&"home".equals(screen)){selected=i;refresh.run();}
            }
            public void onNothingSelected(AdapterView<?> p){}
        });
        grid.setOnItemClickListener((p,v,i,id)->{selected=i;details(list.get(i));});
        int target=selected;grid.setSelection(target);grid.requestFocus();grid.setSelection(target);
        root.addView(text("Flechas para explorar     ·     OK para abrir     ·     Atrás para volver",12,GRAY));
    }
    void cover(LinearLayout parent,Group group,int height){
        FrameLayout frame=new FrameLayout(this);
        frame.setBackground(new GradientDrawable(GradientDrawable.Orientation.TL_BR,new int[]{Color.HSVToColor(new float[]{(group.title.hashCode()&255),.52f,.49f}),NAVY}));
        TextView initial=text(group.title,18,WHITE);initial.setGravity(Gravity.CENTER);initial.setPadding(px(7),0,px(7),0);initial.setTypeface(Typeface.DEFAULT_BOLD);
        frame.addView(initial,-1,-1);
        ImageView image=new ImageView(this);image.setScaleType(ImageView.ScaleType.CENTER_CROP);frame.addView(image,-1,-1);
        parent.addView(frame,-1,height);
        int stamp=epoch;Disk d=disk;boolean online=web;
        Title t=group.items.get(0);
        String lookup=prefs.getString("lookup/"+t.key(),group.title);
        image.post(()->{
            if(stamp!=epoch||isDestroyed())return;
            art.execute(()->{
                if(stamp!=epoch)return;
                Bitmap poster=covers.poster(d,t,group.series,lookup,online);
                if(poster!=null){
                    main.post(()->{if(stamp==epoch){initial.setVisibility(View.GONE);image.setImageBitmap(poster);}});
                }else main.post(()->{
                    if(stamp!=epoch||!frame.isAttachedToWindow()||isDestroyed())return;
                    stills.execute(()->{
                        if(stamp!=epoch)return;
                        Bitmap still=covers.thumbnail(d,t);
                        main.post(()->{
                            if(stamp!=epoch)return;
                            if(still!=null){initial.setVisibility(View.GONE);image.setImageBitmap(still);}
                            else {initial.setTextSize(14);initial.setText(group.title+"\n\nSin imagen");}
                        });
                    });
                });
            });
        });
    }

    void details(Group g){
        current=g;page("details");
        label(g.series?"ALI   /   SERIES":"ALI   /   PELÍCULAS");
        LinearLayout row=line(false);root.addView(row,new LinearLayout.LayoutParams(-1,0,1));
        LinearLayout side=line(true);row.addView(side,px(193),-1);cover(side,g,px(288));gap(row,24);
        LinearLayout info=line(true);row.addView(info,new LinearLayout.LayoutParams(0,-1,1));
        TextView header=text(g.title,26,WHITE);header.setMaxLines(2);info.addView(header);gap(info,10);
        info.addView(text(g.series?"Elige un episodio":"Tu SSD   /   Usb",15,GOLD));gap(info,10);
        action(info,web?"Corregir título del póster":"Activar pósteres en línea",()->{if(web)posterTitle(g);else posterOptions();});gap(info,8);
        ScrollView sc=new ScrollView(this);LinearLayout choices=line(true);sc.addView(choices);
        info.addView(sc,new LinearLayout.LayoutParams(-1,0,1));TextView first=null;
        int lastSeason=-1;
        for(Title t:g.items){
            if(g.series&&t.season!=lastSeason){
                lastSeason=t.season;gap(choices,6);
                choices.addView(text(lastSeason==0?"Especiales":"Temporada "+lastSeason,16,WHITE));gap(choices,7);
            }
            long at=prefs.getLong("at/"+t.path,0);
            String txt=g.series?t.label():"Reproducir";
            if(at>0)txt+=(g.series?"  ·  ":" desde ")+(at/60000)+" min";
            TextView a=action(choices,txt,()->play(t));a.setMaxLines(2);a.setEllipsize(TextUtils.TruncateAt.END);
            if(first==null||t==now)first=a;gap(choices,6);
            if(!g.series){
                if(at>0){action(choices,"Desde el principio",()->{prefs.edit().remove("at/"+t.path).apply();play(t);});gap(choices,8);}
                choices.addView(text(t.path,14,GRAY));gap(choices,10);
            }
        }
        TextView save=action(choices,fav(g)?"★ Quitar de Mi lista":"☆ Añadir a Mi lista",()->{});
        save.setOnClickListener(v->{toggle(g);save.setText(fav(g)?"★ Quitar de Mi lista":"☆ Añadir a Mi lista");});
        if(g.series)choices.addView(text("Usb / "+g.title,13,GRAY));
        gap(choices,6);action(choices,"Volver al catálogo",this::home);
        if(first!=null)first.requestFocus();
    }
    void play(Title t){
        screen="play";epoch++;now=t;
        surface=new PlayerView(this);surface.setKeepScreenOn(true);surface.setControllerShowTimeoutMs(4000);
        setContentView(surface);player=new ExoPlayer.Builder(this).build();surface.setPlayer(player);
        Disk d=disk;
        ProgressiveMediaSource src=new ProgressiveMediaSource.Factory(()->d.source(t.path))
          .createMediaSource(MediaItem.fromUri(Uri.parse("smb://192.168.88.1/Usb/"+Uri.encode(t.path,"/"))));
        player.addListener(new Player.Listener(){
            @Override public void onPlayerError(PlaybackException e){
                toast("No se pudo reproducir. "+e.getErrorCodeName()+" · Revisa el formato y la red.");
            }
            @Override public void onPlaybackStateChanged(int state){
                if(state==Player.STATE_ENDED&&player!=null)prefs.edit().remove("at/"+t.path).apply();
            }
        });
        player.setMediaSource(src);
        long at=prefs.getLong("at/"+t.path,0);
        if(at>0)player.seekTo(at);
        player.prepare();player.play();surface.requestFocus();surface.showController();
    }
    void remember(){
        if(player==null||now==null)return;
        long pos=player.getCurrentPosition();
        if(player.getPlaybackState()==Player.STATE_ENDED)prefs.edit().remove("at/"+now.path).apply();
        else if(pos>3000)prefs.edit().putLong("at/"+now.path,pos).apply();
    }
    void stopVideo(){
        if(player==null)return;
        remember();surface.setPlayer(null);player.release();player=null;surface=null;
    }
    @Override public void onBackPressed(){
        if(player!=null){stopVideo();details(current);}
        else if("details".equals(screen))home();
        else if("scan".equals(screen))login("");
        else if("home".equals(screen)&&section!=1)jump(1);else super.onBackPressed();
    }
    @Override public boolean dispatchKeyEvent(KeyEvent e){
        if(player!=null&&e.getKeyCode()==KeyEvent.KEYCODE_DPAD_CENTER&&!surface.isControllerFullyVisible()){
            if(e.getAction()==KeyEvent.ACTION_DOWN){surface.showController();if(player.isPlaying())player.pause();else player.play();}
            return true;
        }
        return super.dispatchKeyEvent(e);
    }
    @Override protected void onPause(){if(player!=null){player.pause();remember();}super.onPause();}
    @Override protected void onDestroy(){
        epoch++;stopVideo();art.shutdownNow();stills.shutdownNow();
        if(disk!=null)files.execute(disk::close);
        files.shutdown();super.onDestroy();
    }
}