package io.antares.browser;

import android.app.*;
import android.content.*;
import android.content.ClipboardManager;
import android.content.res.Configuration;
import android.graphics.*;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.*;
import android.text.*;
import android.util.TypedValue;
import android.view.*;
import android.view.inputmethod.*;
import android.webkit.*;
import android.widget.*;
import org.json.*;
import java.io.*;
import java.util.*;
import java.util.concurrent.atomic.AtomicInteger;

public final class Browser extends Activity {
    static { System.loadLibrary("antares"); }
    static native boolean filtered(String host);
    final Policy policy=new Policy();
    final List<Tab> tabs=new ArrayList<>();
    final ArrayList<Popup> queue=new ArrayList<>();
    final AtomicInteger ads=new AtomicInteger(), denied=new AtomicInteger();
    final Handler ui=new Handler(Looper.getMainLooper());
    SharedPreferences prefs;
    FrameLayout stage;
    LinearLayout layout;
    TextView counter, jail, badge;
    EditText address;
    ProgressBar progress;
    int bg,ink,panel,sub,accent,soft,cookies;
    boolean dark;
    String shield, zap;
    Tab current;

    static final class Tab {
        WebView web;
        String title="", url="";
        volatile String site="";
        boolean home=true;
    }
    static final class Popup {
        String url, parent;
        int copies=1;
        Popup(String url,String parent){this.url=url;this.parent=parent;}
    }

    @Override public void onCreate(Bundle saved) {
        super.onCreate(saved);
        prefs=getSharedPreferences("antares",MODE_PRIVATE);
        dark=prefs.getBoolean("dark",(getResources().getConfiguration().uiMode & Configuration.UI_MODE_NIGHT_MASK)==Configuration.UI_MODE_NIGHT_YES);
        bg=dark?0xff0f1121:0xfff5f5fc; ink=dark?0xfff3f2ff:0xff191933;
        panel=dark?0xff1e2137:Color.WHITE; sub=dark?0xffb8b9d1:0xff565971;
        accent=dark?0xffc0afff:0xff5631ce; soft=dark?0xff312952:0xffeae4ff;
        ads.set(prefs.getInt("ads",0)); denied.set(prefs.getInt("denied",0)); cookies=prefs.getInt("cookies",0);
        try {
            shield=asset("shield.js"); zap=asset("zap.js");
            policy.loadSuffixes(getAssets().open("psl.txt"));
        } catch(IOException ex){throw new IllegalStateException(ex);}
        for(Map.Entry<String,?> e:prefs.getAll().entrySet()) {
            String key=e.getKey();
            if(key.startsWith("ban:")) policy.bans.put(key.substring(4),(Long)e.getValue());
            if(key.startsWith("off:")) policy.exceptions.add(key.substring(4));
        }
        layout=column(); layout.setBackgroundColor(bg);
        setContentView(layout);
        getWindow().setStatusBarColor(bg); getWindow().setNavigationBarColor(panel);
        if(!dark)getWindow().getDecorView().setSystemUiVisibility(View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR|View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR);
        if(Build.VERSION.SDK_INT>=35){
            layout.setOnApplyWindowInsetsListener((v,i)->{
                Insets a=i.getInsets(WindowInsets.Type.systemBars()|WindowInsets.Type.displayCutout()|WindowInsets.Type.ime());
                v.setPadding(a.left,a.top,a.right,a.bottom); return WindowInsets.CONSUMED;
            });
        }
        LinearLayout top=row(); pad(top,10,7); layout.addView(top);
        badge=button("✦","Protections",this::protections); badge.setTextColor(accent);
        badge.setOnLongClickListener(v->{
            if(!current.home && !current.site.isEmpty() && !policy.root(current.site).isEmpty())
                setBan(current.site,Policy.SESSION);
            else blacklist();
            return true;
        });
        top.addView(badge,box(44,46));
        address=new EditText(this); address.setSingleLine(); address.setSelectAllOnFocus(true);
        address.setTextSize(15); address.setTextColor(ink); address.setHintTextColor(sub);
        address.setHint("Rechercher ou saisir une URL"); address.setBackground(round(panel,16));
        address.setInputType(InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_VARIATION_URI|InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        address.setImeOptions(EditorInfo.IME_ACTION_GO); pad(address,13,0);
        address.setOnEditorActionListener((v,a,e)->{
            if(e==null || e.getAction()==KeyEvent.ACTION_DOWN) submit(address.getText().toString());
            return true;
        });
        top.addView(address,weight(46));
        top.addView(button("⋮","Menu",this::menu),box(42,46));
        progress=new ProgressBar(this,null,android.R.attr.progressBarStyleHorizontal);
        progress.setProgressTintList(android.content.res.ColorStateList.valueOf(accent));
        layout.addView(progress,new LinearLayout.LayoutParams(-1,dp(2)));
        stage=new FrameLayout(this); stage.setFocusableInTouchMode(true);
        layout.addView(stage,new LinearLayout.LayoutParams(-1,0,1));
        LinearLayout bottom=row(); bottom.setBackgroundColor(panel); pad(bottom,4,4);
        bottom.addView(button("‹","Retour",this::onBackPressed),weight(49));
        bottom.addView(button("⌂","Accueil",()->home(current)),weight(49));
        bottom.addView(button("＋","Nouvel onglet",()->newTab("")),weight(49));
        jail=button("File","Quarantaine",this::quarantine); jail.setTextSize(14);
        bottom.addView(jail,weight(49));
        counter=button("1","Onglets",this::tabList); counter.setTextSize(16);
        counter.setBackground(round(soft,15)); counter.setTextColor(accent); bottom.addView(counter,weight(46));
        layout.addView(bottom);
        CookieManager.getInstance().setAcceptCookie(true);
        ServiceWorkerController sw=ServiceWorkerController.getInstance();
        sw.getServiceWorkerWebSettings().setAllowFileAccess(false);
        sw.getServiceWorkerWebSettings().setAllowContentAccess(false);
        sw.setServiceWorkerClient(new ServiceWorkerClient(){
            @Override public WebResourceResponse shouldInterceptRequest(WebResourceRequest req){
                return filter(req,false);
            }
        });
        String incoming=getIntent().getDataString();
        if(saved!=null && saved.getString("url")!=null)incoming=saved.getString("url");
        if(saved!=null && saved.getStringArrayList("session")!=null){
            for(String h:saved.getStringArrayList("session"))policy.bans.put(h,Policy.SESSION);
        }
        newTab(incoming==null?"":incoming);
    }
    @Override protected void onNewIntent(Intent intent){
        super.onNewIntent(intent);
        if(Intent.ACTION_VIEW.equals(intent.getAction()) && intent.getDataString()!=null)
            newTab(intent.getDataString());
    }
    String asset(String name)throws IOException {
        StringBuilder result=new StringBuilder();
        try(BufferedReader r=new BufferedReader(new InputStreamReader(getAssets().open(name),"UTF-8"))){
            for(String s;(s=r.readLine())!=null;)result.append(s).append('\n');
        }
        return result.toString();
    }
    int dp(int d){return Math.round(getResources().getDisplayMetrics().density*d);}
    void pad(View v,int x,int y){v.setPadding(dp(x),dp(y),dp(x),dp(y));}
    LinearLayout column(){LinearLayout l=new LinearLayout(this);l.setOrientation(LinearLayout.VERTICAL);return l;}
    LinearLayout row(){LinearLayout l=new LinearLayout(this);l.setGravity(Gravity.CENTER_VERTICAL);return l;}
    LinearLayout.LayoutParams weight(int h){return new LinearLayout.LayoutParams(0,dp(h),1);}
    LinearLayout.LayoutParams box(int w,int h){return new LinearLayout.LayoutParams(dp(w),dp(h));}
    GradientDrawable round(int color,int r){GradientDrawable g=new GradientDrawable();g.setColor(color);g.setCornerRadius(dp(r));return g;}
    TextView label(String s,int size,int color,boolean bold){
        TextView t=new TextView(this); t.setText(s); t.setTextSize(size); t.setTextColor(color);
        if(bold)t.setTypeface(Typeface.create("sans-serif-medium",Typeface.NORMAL));
        return t;
    }
    TextView button(String s,String desc,Runnable action){
        TextView t=label(s,25,ink,true);t.setContentDescription(desc);t.setGravity(Gravity.CENTER);
        t.setOnClickListener(v->action.run());t.setMinHeight(dp(46));t.setFocusable(true);
        TypedValue a=new TypedValue(); getTheme().resolveAttribute(android.R.attr.selectableItemBackgroundBorderless,a,true);
        t.setForeground(getDrawable(a.resourceId));return t;
    }
    void message(String s){Toast.makeText(this,s,Toast.LENGTH_SHORT).show();}
    void focusPage(){
        stage.requestFocus();
        ((InputMethodManager)getSystemService(INPUT_METHOD_SERVICE)).hideSoftInputFromWindow(address.getWindowToken(),0);
    }
    void update(){
        counter.setText(String.valueOf(tabs.size()));
        jail.setText("File "+queue.size()); jail.setTextColor(queue.isEmpty()?sub:accent);
        badge.setText(policy.exceptions.contains(current.site)?"○":"✦");
        if(!address.hasFocus()) {address.setText(current.home?"":current.url);address.setSelection(0);}
    }
    void submit(String raw){
        String s=raw.trim();
        if(s.isEmpty())return;
        if(s.startsWith("/")){commands(s);return;}
        if(s.regionMatches(true,0,"http://",0,7))s="https://"+s.substring(7);
        if(!s.regionMatches(true,0,"https://",0,8)){
            if(s.matches("(?i)^[a-z][a-z0-9+.-]*:.*") && !s.matches("^[^/:]+:[0-9]+(/.*)?$")){
                message("Seules les adresses HTTPS sont prises en charge.");return;
            }
            s=s.contains(".") && !s.contains(" ")?"https://"+s:"https://duckduckgo.com/?q="+Uri.encode(s);
        }
        open(current,s);
    }
    boolean banned(String h){return !policy.match(h,System.currentTimeMillis()).isEmpty();}
    void newTab(String url){
        if(tabs.size()>=12){message("Ferme un onglet avant d’en ajouter un autre (12 maximum).");return;}
        Tab t=new Tab();tabs.add(t);select(t);if(!url.isEmpty())open(t,url);
    }
    void select(Tab t){
        if(current!=null && current.web!=null)current.web.onPause();
        current=t;stage.removeAllViews();focusPage();
        if(t.home)home(t);
        else {stage.addView(t.web);t.web.onResume();progress.setProgress(t.web.getProgress());update();}
    }
    void destroyWeb(Tab t){
        if(t.web==null)return;
        WebView w=t.web; t.web=null; if(w.getParent()==stage)stage.removeView(w);
        w.stopLoading();w.destroy();
    }
    void close(Tab t){
        int i=tabs.indexOf(t);if(i<0)return;
        destroyWeb(t);tabs.remove(i);
        if(tabs.isEmpty())newTab("");else if(current==t)select(tabs.get(Math.min(i,tabs.size()-1)));else update();
    }
    void open(Tab t,String raw){
        String url=Policy.clean(raw),h=Policy.host(url);
        if(h.isEmpty()){message("Adresse HTTPS invalide ou non prise en charge.");return;}
        if(banned(h)){denied.incrementAndGet();message("Domaine banni · "+h);return;}
        focusPage();if(t.web==null)t.web=createWeb(t);
        t.url=url;t.site=h;t.home=false;t.title=h;
        if(t==current){stage.removeAllViews();stage.addView(t.web);t.web.onResume();update();}
        t.web.loadUrl(url);
    }
    WebResourceResponse refused(){
        return new WebResourceResponse("text/plain","UTF-8",403,"Blocked",Collections.singletonMap("Cache-Control","no-store"),
            new ByteArrayInputStream("Antares : requête bloquée.".getBytes(java.nio.charset.StandardCharsets.UTF_8)));
    }
    WebResourceResponse filter(WebResourceRequest req,boolean off){
        String h=Policy.domain(req.getUrl().getHost());
        if(banned(h)){denied.incrementAndGet();return refused();}
        if(!off && !req.isForMainFrame() && filtered(h)){ads.incrementAndGet();return refused();}
        return null;
    }
    WebView createWeb(final Tab t){
        WebView w=new WebView(this); WebSettings s=w.getSettings();
        s.setAllowFileAccess(false);s.setAllowContentAccess(false);s.setGeolocationEnabled(false);
        s.setMixedContentMode(WebSettings.MIXED_CONTENT_NEVER_ALLOW);s.setSafeBrowsingEnabled(true);
        s.setJavaScriptEnabled(true);s.setDomStorageEnabled(true);s.setSupportMultipleWindows(true);
        s.setJavaScriptCanOpenWindowsAutomatically(true);s.setMediaPlaybackRequiresUserGesture(true);
        s.setBuiltInZoomControls(true);s.setDisplayZoomControls(false);s.setUseWideViewPort(true);s.setLoadWithOverviewMode(true);
        if(Build.VERSION.SDK_INT>=33)s.setAlgorithmicDarkeningAllowed(dark);
        CookieManager.getInstance().setAcceptThirdPartyCookies(w,false);
        w.setDownloadListener((url,ua,disposition,type,length)->message("Téléchargement désactivé dans cette version."));
        w.setWebViewClient(new WebViewClient(){
            @Override public WebResourceResponse shouldInterceptRequest(WebView v,WebResourceRequest req){
                return filter(req,policy.exceptions.contains(t.site));
            }
            @Override public boolean shouldOverrideUrlLoading(WebView v,WebResourceRequest req){
                String url=req.getUrl().toString(), h=Policy.host(url);
                if(banned(h)){denied.incrementAndGet();if(req.isForMainFrame())message("Destination bannie");return true;}
                if(!req.isForMainFrame())return false;
                if(h.isEmpty())return true;
                if(req.hasGesture() && "GET".equals(req.getMethod()) && !Policy.clean(url).equals(url)){
                    v.loadUrl(Policy.clean(url));return true;
                }
                return false;
            }
            @Override public void onPageStarted(WebView v,String url,Bitmap icon){
                if(v!=t.web)return;
                String h=Policy.host(url);
                if(h.isEmpty()||banned(h)){v.stopLoading();home(t);return;}
                t.url=url;t.site=h;t.title=h;
                if(t==current&&!t.home){focusPage();update();}
            }
            @Override public void doUpdateVisitedHistory(WebView v,String url,boolean reload){
                if(v!=t.web || Policy.host(url).isEmpty())return;
                t.url=url;t.site=Policy.host(url);if(t==current)update();
            }
            @Override public void onPageFinished(WebView v,String url){
                if(v!=t.web||!url.equals(v.getUrl())||policy.exceptions.contains(t.site))return;
                String selectors=prefs.getString("zap:"+t.site,"[]");
                v.evaluateJavascript(shield+"("+selectors+","+dark+")",n->{
                    try{cookies+=Math.max(0,Math.min(100,Integer.parseInt(n)));}catch(Exception ignored){}
                });
            }
            @Override public boolean onRenderProcessGone(WebView v,RenderProcessGoneDetail detail){
                if(t.web==v){destroyWeb(t);home(t);message("Page interrompue. Rouvre-la depuis l’accueil.");}
                return true;
            }
        });
        w.setWebChromeClient(new WebChromeClient(){
            @Override public void onProgressChanged(WebView v,int n){if(t==current&&!t.home)progress.setProgress(n==100?0:n);}
            @Override public void onReceivedTitle(WebView v,String title){if(title!=null)t.title=title;}
            @Override public void onPermissionRequest(PermissionRequest p){p.deny();}
            @Override public boolean onCreateWindow(WebView v,boolean dialog,boolean gesture,Message result){
                if(v!=t.web || queue.size()>=30 || captures>=3 || banned(t.site))return false;
                capture(t.site,result);return true;
            }
        });
        return w;
    }
    int captures;
    void capture(final String parent,Message result){
        // A short-lived transport with network and script execution disabled.
        captures++;
        WebView sink=new WebView(this);
        WebSettings s=sink.getSettings();
        s.setBlockNetworkLoads(true);s.setAllowContentAccess(false);s.setAllowFileAccess(false);
        s.setJavaScriptEnabled(false);s.setDomStorageEnabled(false);s.setSupportMultipleWindows(true);
        sink.setDownloadListener((a,b,c,d,e)->{});
        final class Trap extends WebViewClient {
            boolean done;
            void finish(String raw){
                if(done)return;
                done=true;captures--;
                String h=Policy.host(raw);
                if(banned(h))denied.incrementAndGet();
                else if(!isFinishing() && !isDestroyed() && !banned(parent)){
                    String url=h.isEmpty()||raw.length()>4096?"":raw;
                    Popup found=null;
                    for(Popup p:queue)if(p.parent.equals(parent)&&p.url.equals(url))found=p;
                    if(found!=null)found.copies++;else if(queue.size()<30)queue.add(new Popup(url,parent));
                    update();
                }
                ui.post(()->{sink.stopLoading();sink.destroy();});
            }
            @Override public boolean shouldOverrideUrlLoading(WebView v,WebResourceRequest r){
                if(r.isForMainFrame())finish(r.getUrl().toString());return true;
            }
            @Override public WebResourceResponse shouldInterceptRequest(WebView v,WebResourceRequest r){
                if(r.isForMainFrame())ui.post(()->finish(r.getUrl().toString()));return refused();
            }
            @Override public void onPageStarted(WebView v,String url,Bitmap icon){v.stopLoading();finish(url);}
            @Override public boolean onRenderProcessGone(WebView v,RenderProcessGoneDetail d){finish("");return true;}
        }
        Trap trap=new Trap();sink.setWebViewClient(trap);
        ((WebView.WebViewTransport)result.obj).setWebView(sink);result.sendToTarget();
        ui.postDelayed(()->trap.finish(""),2000);
    }
    void quarantine(){
        ArrayList<String> items=new ArrayList<>();
        ArrayList<Popup> snapshot=new ArrayList<>(queue);
        for(Popup p:snapshot)items.add((p.url.isEmpty()?"Adresse inconnue":Policy.host(p.url))+"  ×"+p.copies+"\nDepuis "+p.parent);
        if(items.isEmpty()){info("Quarantaine vide","Les fenêtres demandées par les sites sont retenues ici. Ouvre seulement les destinations que tu reconnais.");return;}
        items.add("Tout vider");
        choose("Quarantaine",items,i->{
            if(i==snapshot.size()){queue.clear();update();return;}
            Popup p=snapshot.get(i);
            AlertDialog.Builder b=dialog().setTitle("Depuis "+p.parent)
                .setMessage(p.url.isEmpty()?"Destination inconnue. Ouverture refusée.":Policy.host(p.url)+"\n\n"+p.url)
                .setNegativeButton("Supprimer",(d,k)->{queue.remove(p);update();})
                .setNeutralButton("Bannir la source",(d,k)->banMenu(p.parent));
            if(!p.url.isEmpty())b.setPositiveButton("Ouvrir",(d,k)->{
                if(tabs.size()<12){queue.remove(p);newTab(p.url);update();}
                else message("Limite de 12 onglets.");
            });
            b.show();
        });
    }
    AlertDialog.Builder dialog(){return new AlertDialog.Builder(this,dark?android.R.style.Theme_Material_Dialog_Alert:android.R.style.Theme_Material_Light_Dialog_Alert);}
    interface Choice{void apply(int index);}
    void choose(String title,List<String> items,Choice action){
        dialog().setTitle(title).setItems(items.toArray(new String[0]),(d,i)->action.apply(i)).setNegativeButton("Fermer",null).show();
    }
    void info(String title,String body){dialog().setTitle(title).setMessage(body).setPositiveButton("OK",null).show();}
    void tabList(){
        ArrayList<String> entries=new ArrayList<>();
        for(Tab t:tabs)entries.add((t==current?"●  ":"")+ (t.home?"Accueil":t.site+"\n"+t.title));
        entries.add("＋  Nouvel onglet");entries.add("Fermer l’onglet actif");
        choose("Onglets",entries,i->{if(i==tabs.size())newTab("");else if(i>tabs.size())close(current);else select(tabs.get(i));});
    }
    void banMenu(String host){
        if(host.isEmpty()){blacklist();return;}
        String root=policy.root(host);
        if(root.isEmpty()){message("Suffixe public non autorisé.");return;}
        List<String> names=new ArrayList<>(Arrays.asList("Bannir définitivement","Bannir pour 24 h","Bannir pour cette session"));
        if(!root.equals(host))names.add("Étendre à "+root+"…");
        choose(host+" et ses sous-domaines",names,i->{
            if(i==3){banMenu(root);return;}
            long until=i==0?0:i==1?System.currentTimeMillis()+86400000L:-1;
            setBan(host,until);
        });
    }
    void setBan(String host,long until){
            policy.bans.put(host,until);
            if(until>=0)prefs.edit().putLong("ban:"+host,until).apply();else prefs.edit().remove("ban:"+host).apply();
            queue.removeIf(p->banned(p.parent)||banned(Policy.host(p.url)));
            for(Tab t:tabs)if(banned(t.site)){destroyWeb(t);t.url="";t.site="";home(t);}
            update();message("Domaine banni · "+host);
    }
    void exchange(){
        JSONArray list=new JSONArray();
        for(String domain:new TreeSet<>(policy.bans.keySet())){
            long expiry=policy.bans.get(domain);
            if(expiry>0 && expiry<=System.currentTimeMillis())continue;
            list.put(new JSONArray().put(domain).put(expiry));
        }
        String json=list.toString();
        choose("Règles locales",Arrays.asList("Copier la liste JSON ("+list.length()+")","Importer du JSON…"),i->{
            if(i==0){
                ClipboardManager cb=(ClipboardManager)getSystemService(CLIPBOARD_SERVICE);
                cb.setPrimaryClip(ClipData.newPlainText("Antares",json));
                message("Règles copiées dans le presse-papiers.");
                return;
            }
            EditText input=new EditText(this);input.setTextColor(ink);input.setHintTextColor(sub);
            input.setMaxLines(6);input.setHint("Colle la liste JSON");input.setFilters(new InputFilter[]{new InputFilter.LengthFilter(65536)});
            dialog().setTitle("Vérifier l’import").setView(input).setNegativeButton("Annuler",null)
                .setPositiveButton("Vérifier",(d,k)->validateRules(input.getText().toString())).show();
        });
    }
    void validateRules(String text){
        try{
            JSONArray items=new JSONArray(text);
            Map<String,Long> next=new TreeMap<>();
            if(items.length()==0||items.length()>200)throw new IllegalArgumentException();
            for(int i=0;i<items.length();i++){
                JSONArray pair=items.getJSONArray(i);
                String host=Policy.domain(pair.getString(0));
                long expiry=pair.getLong(1);
                if(pair.length()!=2 || policy.root(host).isEmpty() || !host.contains(".") ||
                    expiry< -1 || (expiry>0 && expiry<=System.currentTimeMillis()))throw new IllegalArgumentException();
                if(!policy.bans.containsKey(host)||!banned(host))next.put(host,expiry);
            }
            if(next.isEmpty()){message("Aucune nouvelle règle.");return;}
            dialog().setTitle("Ajouter "+next.size()+" domaines ?")
                .setMessage(TextUtils.join("\n",next.keySet())+"\n\nLes pages correspondantes seront fermées.")
                .setNegativeButton("Annuler",null).setPositiveButton("Ajouter",(d,k)->{
                    SharedPreferences.Editor edit=prefs.edit();
                    for(Map.Entry<String,Long> e:next.entrySet()){
                        policy.bans.put(e.getKey(),e.getValue());
                        if(e.getValue()>=0)edit.putLong("ban:"+e.getKey(),e.getValue());
                        else edit.remove("ban:"+e.getKey());
                    }
                    edit.apply();
                    queue.removeIf(p->banned(p.parent)||banned(Policy.host(p.url)));
                    for(Tab t:tabs)if(banned(t.site)){destroyWeb(t);t.url="";t.site="";home(t);}
                    update();message("Règles ajoutées.");
                }).show();
        }catch(Exception ex){message("Liste invalide, expirée ou supérieure à 200 domaines.");}
    }
    void blacklist(){
        ArrayList<String> keys=new ArrayList<>(),names=new ArrayList<>();
        long now=System.currentTimeMillis();
        for(String h:new TreeSet<>(policy.bans.keySet())){
            long expiry=policy.bans.get(h);if(expiry>0&&expiry<=now)continue;
            keys.add(h);names.add(h+"\n"+(expiry<0?"Session":expiry==0?"Permanent":"Jusqu’au "+java.text.DateFormat.getDateTimeInstance().format(new Date(expiry))));
        }
        if(keys.isEmpty()){info("Domaines bannis","Aucune règle active.");return;}
        choose("Toucher pour restaurer",names,i->{
            String h=keys.get(i);policy.bans.remove(h);prefs.edit().remove("ban:"+h).apply();message("Rétabli · "+h);
        });
    }
    void protections(){
        String h=current.home?"":current.site;
        if(h.isEmpty()){stats();return;}
        boolean off=policy.exceptions.contains(h);
        choose(h,Arrays.asList("Bannir ce domaine…",off?"Réactiver le filtre":"Suspendre le filtre ici","Zap · masquer un élément","Annuler les masquages de ce site","Domaines bannis","Statistiques"),i->{
            switch(i){
                case 0:banMenu(h);break;
                case 1:
                    if(off){policy.exceptions.remove(h);prefs.edit().remove("off:"+h).apply();}
                    else{policy.exceptions.add(h);prefs.edit().putBoolean("off:"+h,true).apply();}
                    current.web.reload();update();break;
                case 2:if(off)message("Réactive le filtre pour utiliser Zap.");else pick();break;
                case 3:prefs.edit().remove("zap:"+h).apply();current.web.reload();break;
                case 4:blacklist();break;
                case 5:stats();break;
            }
        });
    }
    void pick(){
        message("Touche l’élément à masquer dans les 15 secondes.");
        WebView w=current.web;String url=current.url,host=current.site;
        w.evaluateJavascript(zap,null);
        ui.postDelayed(new Runnable(){
            int attempts;
            public void run(){
                if(w!=current.web || !url.equals(current.url)||current.home)return;
                w.evaluateJavascript("String(window.__antaresPicked||'').slice(0,1500)",value->{
                    try{
                        Object decoded=new JSONTokener(value).nextValue();
                        if(!(decoded instanceof String))return;
                        String path=(String)decoded;
                        if(path.isEmpty()){if(++attempts<50)ui.postDelayed(this,300);return;}
                        if(!path.matches("body(>[a-z0-9-]+:nth-of-type[(][0-9]+[)]){1,49}"))return;
                        JSONArray arr=new JSONArray(prefs.getString("zap:"+host,"[]"));
                        if(arr.length()>=50)arr.remove(0);
                        arr.put(path);prefs.edit().putString("zap:"+host,arr.toString()).apply();
                        message("Masquage enregistré · "+host);
                    }catch(Exception ignored){}
                });
            }
        },300);
    }
    void stats(){
        info("Bilan local",ads.get()+" requêtes publicitaires ou de suivi bloquées\n"+denied.get()+" tentatives vers des domaines bannis\n"+cookies+" éléments de consentement repérés\n\nMasquer une bannière ne refuse pas les cookies. Les compteurs ne mesurent ni les octets ni les secondes gagnées.");
    }
    void section(LinearLayout l,String text){
        TextView t=label(text,14,sub,true);t.setLetterSpacing(.055f);t.setPadding(0,dp(22),0,dp(10));l.addView(t);
    }
    void tile(LinearLayout l,String text,Runnable action){
        TextView t=button(text,text,action); t.setTextSize(16); t.setBackground(round(panel,16));t.setGravity(Gravity.CENTER_VERTICAL);
        pad(t,17,12); t.setMaxLines(2);t.setEllipsize(TextUtils.TruncateAt.END);
        LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,-2);lp.bottomMargin=dp(7);l.addView(t,lp);
    }
    void home(Tab t){
        t.home=true;if(t.web!=null)t.web.onPause();
        if(t!=current)return;
        stage.removeAllViews();focusPage();progress.setProgress(0);update();
        ScrollView scroll=new ScrollView(this);LinearLayout l=column();pad(l,20,18);scroll.addView(l);stage.addView(scroll);
        int hour=Calendar.getInstance().get(Calendar.HOUR_OF_DAY);
        boolean night=hour>=18||hour<5;
        TextView logo=label("✦   ANTARES",14,accent,true);logo.setLetterSpacing(.14f);l.addView(logo);
        TextView greeting=label(night?"Bonsoir.":"Bonjour.",36,ink,true);pad(greeting,0,9);l.addView(greeting);
        LinearLayout card=column();card.setBackground(round(0xff211d45,24));pad(card,20,18);l.addView(card);
        card.addView(label("BOUCLIER   /   DEPUIS L’INSTALLATION",11,0xffc6bafc,true));
        card.addView(label(java.text.NumberFormat.getInstance().format(ads.get()+denied.get()),38,0xff74f4c9,true));
        card.addView(label("requêtes bloquées",16,Color.WHITE,true));
        TextView note=label(cookies+" éléments de cookies détectés   ›",13,0xffd2caff,false);note.setPadding(0,dp(13),0,0);card.addView(note);
        card.setOnClickListener(v->stats());
        if(t.web!=null && !banned(t.site)){
            section(l,"REPRENDRE");
            tile(l,"↗   "+t.site,()->{t.home=false;select(t);});
        }
        section(l,night?"POUR CE SOIR":"À DÉCOUVRIR");
        tile(l,night?"◎   Wikipédia  ·  Au hasard":"◎   Radio-Canada  ·  Actualités",()->open(t,night?"https://fr.wikipedia.org/wiki/Spécial:Page_au_hasard":"https://ici.radio-canada.ca/"));
        tile(l,"✳   DuckDuckGo  ·  Recherche",()->open(t,"https://duckduckgo.com/"));
        section(l,"OUTILS");
        tile(l,"▤   Quarantaine   ·   "+queue.size(),this::quarantine);
        tile(l,"⊘   Domaines bannis",this::blacklist);
        tile(l,"⌘   Commandes",this::palette);
    }
    void reader(){
        if(current.home){message("Ouvre un article d’abord.");return;}
        current.web.evaluateJavascript("(function(){let e=document.querySelector('article,main')||document.body;return e?e.innerText.slice(0,40000):''})()",value->{
            try{
                String body=(String)new JSONTokener(value).nextValue();
                if(body.trim().isEmpty()){message("Aucun texte disponible.");return;}
                int minutes=Math.max(1,(int)Math.ceil(body.split("\\s+").length/220.0));
                info("Lecture · environ "+minutes+" min",body);
            }catch(Exception e){message("Page illisible.");}
        });
    }
    void menu(){
        choose("Antares",Arrays.asList("Recharger","Avancer","Lecture texte","Rechercher dans la page","Protections du site","Domaines bannis","Quarantaine","Commandes  ·  Ctrl + K",dark?"Thème clair":"Thème sombre","Fermer cet onglet","À propos","Importer ou exporter les bannissements"),i->{
            switch(i){
                case 0:if(current.home)home(current);else current.web.reload();break;
                case 1:if(!current.home&&current.web.canGoForward())current.web.goForward();break;
                case 2:reader();break;
                case 3:find();break;
                case 4:protections();break;
                case 5:blacklist();break;
                case 6:quarantine();break;
                case 7:palette();break;
                case 8:dialog().setTitle("Changer de thème ?").setMessage("Le rechargement ferme les autres onglets et vide la quarantaine.")
                    .setPositiveButton("Changer",(d,k)->{prefs.edit().putBoolean("dark",!dark).apply();recreate();}).setNegativeButton("Annuler",null).show();break;
                case 9:close(current);break;
                case 11:exchange();break;
                case 10:info("Antares 0.1 · Test","Android WebView + filtre C++ local. Navigation HTTPS. Recherche via DuckDuckGo. Les onglets partagent cookies et stockage. Ce prototype ne garantit pas la coupure des sockets ou des redirections. Évite de l’utiliser pour tes opérations sensibles.\n\nListe des suffixes publics · Mozilla Public License 2.0 · publicsuffix.org");break;
            }
        });
    }
    void find(){
        if(current.home)return;
        WebView w=current.web;
        EditText input=new EditText(this);input.setTextColor(ink);input.setSingleLine();
        AlertDialog d=dialog().setTitle("Rechercher").setView(input).setPositiveButton("Suivant",null).setNeutralButton("Précédent",null).setNegativeButton("Fermer",null).show();
        d.getButton(-1).setOnClickListener(v->w.findNext(true));d.getButton(-3).setOnClickListener(v->w.findNext(false));
        w.setFindListener((a,n,end)->{if(end)d.setTitle(n==0?"Aucun résultat":(a+1)+" / "+n);});
        input.addTextChangedListener(new TextWatcher(){
            public void onTextChanged(CharSequence s,int start,int before,int count){w.findAllAsync(s.toString());}
            public void beforeTextChanged(CharSequence s,int start,int count,int after){}
            public void afterTextChanged(Editable e){}
        });
        d.setOnDismissListener(v->{w.setFindListener(null);w.clearMatches();});
    }
    final String[] actions={"/onglets","/nouveau","/bannir","/file","/lecture","/chercher","/stats","/accueil"};
    void palette(){choose("Commandes rapides",Arrays.asList(actions),i->commands(actions[i]));}
    void commands(String cmd){
        focusPage();update();
        switch(cmd){
            case "/onglets":tabList();break;case "/nouveau":newTab("");break;
            case "/bannir":banMenu(current.home?"":current.site);break;case "/file":quarantine();break;
            case "/lecture":reader();break;case "/chercher":find();break;
            case "/stats":stats();break;case "/accueil":home(current);break;default:palette();
        }
    }
    @Override public boolean dispatchKeyEvent(KeyEvent e){
        if(e.getKeyCode()==KeyEvent.KEYCODE_K && (e.isCtrlPressed()||e.isMetaPressed())){
            if(e.getAction()==KeyEvent.ACTION_DOWN)palette();return true;
        }
        return super.dispatchKeyEvent(e);
    }
    @Override public void onBackPressed(){
        if(address.hasFocus()){focusPage();update();}
        else if(!current.home && current.web.canGoBack())current.web.goBack();
        else if(!current.home)home(current);
        else if(tabs.size()>1)close(current);else super.onBackPressed();
    }
    @Override protected void onSaveInstanceState(Bundle b){
        super.onSaveInstanceState(b);b.putString("url",current.home?"":current.url);
        ArrayList<String> session=new ArrayList<>();
        for(Map.Entry<String,Long> e:policy.bans.entrySet())if(e.getValue()==Policy.SESSION)session.add(e.getKey());
        b.putStringArrayList("session",session);
    }
    @Override protected void onPause(){
        prefs.edit().putInt("ads",ads.get()).putInt("denied",denied.get()).putInt("cookies",cookies).apply();
        if(current.web!=null)current.web.onPause();super.onPause();
    }
    @Override protected void onResume(){super.onResume();if(!current.home)current.web.onResume();}
    @Override protected void onDestroy(){
        ServiceWorkerController.getInstance().setServiceWorkerClient(null);
        for(Tab t:tabs)destroyWeb(t);
        super.onDestroy();
    }
}
