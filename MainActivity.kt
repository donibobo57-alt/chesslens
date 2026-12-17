package com.chesslens
import android.app.*
import android.content.*
import android.graphics.*
import android.graphics.drawable.GradientDrawable
import android.media.projection.*
import android.os.*
import android.provider.Settings
import android.view.*
import android.widget.*
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.first

@Suppress("DEPRECATION")
class MainActivity: Activity(){
 private val jobs=CoroutineScope(SupervisorJob()+Dispatchers.Main)
 private val repo by lazy { SettingsRepository(this) }
 private lateinit var page:LinearLayout
 private lateinit var start:Button
 private lateinit var note:TextView
 private fun dp(i:Int)=(i*resources.displayMetrics.density).toInt()
 private val palette=listOf("Lagoon" to 0xff66e6ca.toInt(),"Iris" to 0xffbea4ff.toInt(),"Ember" to 0xffffab7b.toInt(),"Glacier" to 0xff85cbff.toInt())
 private val themePrefs by lazy { getSharedPreferences("palette",0) }
 private val themeIndex get()=themePrefs.getInt("choice",0).coerceIn(0,3)
 private val ui by lazy { getSharedPreferences("ui",0) }
 private var cur:LensSettings?=null
 private val blue get()=themePrefs.getInt("custom",0).let{ if(it!=0) it else palette[themeIndex].second }
 private fun title()=(ui.getString("title","") ?: "").ifBlank{ if(Edition.pro(this)) "ChessLens Pro" else "ChessLens" }
 private fun redraw(){ jobs.launch{ render(repo.flow.first()) } }
 private fun pick(id:Int){ startActivityForResult(Intent(Intent.ACTION_OPEN_DOCUMENT).setType("image/*").addCategory(Intent.CATEGORY_OPENABLE),id) }
 private fun askTitle(){
  val input=EditText(this).apply{ setText(ui.getString("title","")); setSingleLine(true) }
  AlertDialog.Builder(this).setTitle("Titre de l'app").setView(input)
   .setPositiveButton("OK"){_,_-> ui.edit().putString("title",input.text.toString().trim()).apply(); redraw() }
   .setNegativeButton("Annuler",null).show()
 }
 private fun askColor(){
  val input=EditText(this).apply{ setHint("#66E6CA"); setSingleLine(true) }
  AlertDialog.Builder(this).setTitle("Couleur perso (code hex)").setView(input)
   .setPositiveButton("OK"){_,_->
    val c=runCatching{ Color.parseColor(input.text.toString().trim().let{ if(it.startsWith("#")) it else "#"+it }) }.getOrNull()
    if(c!=null){ themePrefs.edit().putInt("custom",c or (0xff shl 24)).apply(); jobs.launch{ repo.update{ it.copy(accent=blue) }; render(repo.flow.first()) } }
   }
   .setNegativeButton("Annuler",null).show()
 }
 private fun gradient()=GradientDrawable(GradientDrawable.Orientation.TL_BR,intArrayOf(Color.rgb(Color.red(blue)/3,Color.green(blue)/3,Color.blue(blue)/3),0xe6171f2a.toInt(),0xe610151e.toInt())).apply{cornerRadius=dp(24).toFloat();setStroke(dp(1),Color.argb(80,Color.red(blue),Color.green(blue),Color.blue(blue)))}
 private fun selectTheme(index:Int){
  themePrefs.edit().putInt("choice",index).putInt("custom",0).apply()
  jobs.launch{repo.update{it.copy(accent=blue)};render(repo.flow.first())}
 }
 private fun bg(c:Int)=GradientDrawable().apply{setColor(c);cornerRadius=dp(18).toFloat()}
 private fun label(t:String,size:Float=15f,heavy:Boolean=false)=TextView(this).apply{
  text=t;textSize=size;setTextColor(if(heavy)Color.WHITE else 0xffb6b6bf.toInt())
  if(heavy)typeface=Typeface.create("sans-serif-medium",Typeface.BOLD)
  setPadding(dp(6),dp(8),dp(6),dp(8))
 }
 private fun stack()=LinearLayout(this).apply{orientation=LinearLayout.VERTICAL}
 private fun add(view:View){page.addView(view,LinearLayout.LayoutParams(-1,-2).apply{bottomMargin=dp(10)})}
 private fun button(t:String,primary:Boolean=false,click:()->Unit)=Button(this).apply{
  text=t;isAllCaps=false;minHeight=dp(52);textSize=16f;background=bg(if(primary)blue else 0xd919212c.toInt())
  setTextColor(if(primary)0xff081a1d.toInt() else Color.WHITE);setOnClickListener{click()}
 }
 private fun group(t:String,fill:LinearLayout.()->Unit){
  val inner=stack().apply{visibility=View.GONE;setPadding(dp(14),0,dp(14),dp(14));fill()}
  add(stack().apply{background=bg(0xd9151d28.toInt())
   addView(button("$t   ›"){val show=inner.visibility!=View.VISIBLE;inner.visibility=if(show)View.VISIBLE else View.GONE
    (getChildAt(0) as Button).text=t+if(show)"   ⌄" else "   ›"
    if(show && getSharedPreferences("ui",0).getBoolean("motion",true)){inner.alpha=0f;inner.animate().alpha(1f).setDuration(155).start()}
   });addView(inner)
  })
 }
 private fun LinearLayout.toggle(t:String,on:Boolean,change:(Boolean)->Unit){
  addView(Switch(this@MainActivity).apply{text=t;textSize=16f;minHeight=dp(52);setTextColor(Color.WHITE);isChecked=on;setOnCheckedChangeListener{_,v->change(v)}})
 }
 private fun LinearLayout.slider(t:String,v:Int,low:Int,high:Int,step:Int,change:(Int)->Unit){
  val title=label("$t · $v");addView(title)
  addView(SeekBar(this@MainActivity).apply{max=(high-low)/step;progress=(v-low)/step;minimumHeight=dp(44)
   setOnSeekBarChangeListener(object:SeekBar.OnSeekBarChangeListener{
    override fun onStartTrackingTouch(bar:SeekBar){}
    override fun onProgressChanged(bar:SeekBar,pos:Int,user:Boolean){title.text="$t · "+(low+pos*step)}
    override fun onStopTrackingTouch(bar:SeekBar){change(low+bar.progress*step)}
   })
  })
 }
 private fun save(change:(LensSettings)->LensSettings){jobs.launch{repo.update(change)}}
 override fun onCreate(state:Bundle?){
  super.onCreate(state);window.statusBarColor=Color.BLACK;window.navigationBarColor=Color.BLACK
  val root=ScrollView(this).apply{setBackgroundColor(0xff0a1018.toInt())}
  page=stack().apply{setPadding(dp(18),dp(32),dp(18),dp(48))}
  root.addView(page);setContentView(root)
  jobs.launch{repo.migrate();render(repo.flow.first())}
 }
 private fun render(s:LensSettings){
  page.removeAllViews()
  cur=s
  add(label("♞   "+title(),29f,true).apply{setTextColor(blue);setOnClickListener{askTitle()}})
  val quick=LinearLayout(this)
  listOf("Fond" to { pick(7) },"Icône" to { pick(8) },"Titre" to { askTitle() },"Couleur" to { askColor() }).forEach{ (n,a)->
   quick.addView(button(n){ a() }.apply{ textSize=13f;setPadding(0,0,0,0) },LinearLayout.LayoutParams(0,-2,1f).apply{marginEnd=dp(4)})
  }
  add(quick)
  run{
   val row=LinearLayout(this)
   palette.forEachIndexed{i,pair->
    row.addView(button(pair.first){selectTheme(i)}.apply{
     textSize=13f;setTextColor(if(i==themeIndex)0xff091016.toInt() else pair.second)
     background=bg(if(i==themeIndex)pair.second else 0xd919212c.toInt())
     isSelected=i==themeIndex;setPadding(0,0,0,0)
    },LinearLayout.LayoutParams(0,-2,1f).apply{marginEnd=dp(4)})
   }
   add(row)
  }
  add(stack().apply{
   background=gradient();setPadding(dp(14),dp(12),dp(14),dp(12))
   addView(label("ON-DEVICE    /    ENGINE",11f,true).apply{setTextColor(blue);letterSpacing=.11f});addView(label("ChessLens Human 1.0",22f,true))
   addView(label("Position analysis with human-style choices."))
   addView(MistakeLevel(this@MainActivity) {})
   addView(label("Chance of a weaker choice when a suitable alternative exists. Applies to arrows and Auto Play.",13f))
  })
  note=label("");add(note)
  start=button("Start session",true){begin()};add(start);refresh()
  group("Analysis"){
   toggle("Full strength",s.unlimited){v->save{it.copy(unlimited=v)}}
   slider("Strength",s.elo,1350,2850,50){v->save{it.copy(elo=v,unlimited=false)}}
   slider("Depth",s.depth,1,20,1){v->save{it.copy(depth=v)}}
   slider("Time in ms",s.time,100,2000,100){v->save{it.copy(time=v)}}
   slider("Suggestions",s.candidates,1,3,1){v->save{it.copy(candidates=v)}}
   toggle("Evaluation",s.evaluation){v->save{it.copy(evaluation=v)}}
   toggle("Black at bottom",s.boardBlack){v->save{it.copy(black=v,boardBlack=v)}}
  }
  group("Appearance"){
   toggle("Motion",s.motion){v->getSharedPreferences("ui",0).edit().putBoolean("motion",v).apply();save{it.copy(motion=v)}}
   slider("Arrow opacity", (s.opacity*100).toInt().coerceIn(45,75),45,75,5){v->save{it.copy(opacity=v/100f)}}
   slider("Arrow width",s.thickness.toInt(),2,12,1){v->save{it.copy(thickness=v.toFloat())}}
   toggle("Board outline",s.outline){v->save{it.copy(outline=v)}}
   toggle("Grid",s.grid){v->save{it.copy(grid=v)}}
   run{
    slider("Taille de l'icône",s.iconSize,28,64,2){v->save{it.copy(iconSize=v)}}
    for((name,id) in listOf("Choisir le fond" to 7,"Choisir l'icône" to 8))addView(button(name){startActivityForResult(Intent(Intent.ACTION_OPEN_DOCUMENT).setType("image/*").addCategory(Intent.CATEGORY_OPENABLE),id)})
    addView(button("Modifier le titre"){askTitle()})
    addView(button("Couleur perso"){askColor()})
    slider("Assombrir le fond",ui.getInt("dim",40),0,80,10){v->ui.edit().putInt("dim",v).apply();cur?.let{applyWall(it)}}
    addView(button("Réinitialiser le thème"){ui.edit().remove("title").remove("dim").apply();save{it.copy(wallpaper="",mascot="",iconSize=38)};selectTheme(0)})
   }
  }
  group("Setup & help"){
   addView(label("Start a session, then open a board. Tap Lens for board setup and piece sets. End screen sharing from the notification."))
   addView(label("Bot practice uses Accessibility for taps. Double-press Volume Up to stop automatic moves."))
   addView(button("Accessibility settings"){startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))})
   toggle("Promote to queen",s.queenOnly){v->save{it.copy(queenOnly=v)}}
   if(Edition.pro(this@MainActivity))slider("Game limit · 0 unlimited",s.nightLimit,0,50,1){v->save{it.copy(nightLimit=v)}}
   addView(button("Export source and licenses"){startActivityForResult(Intent(Intent.ACTION_CREATE_DOCUMENT).setType("application/zip").putExtra(Intent.EXTRA_TITLE,"ChessLens-source.zip"),4)})
   addView(label("ChessLens 1.0.5.4 · Includes Stockfish 19 under GPLv3",13f))
  }
  add(button("Share or import settings"){ConfigFiles.open(this)})
  applyWall(s)
 }
 private fun applyWall(s:LensSettings){
  val root=page.parent as? ScrollView ?: return
  if(s.wallpaper.isEmpty()){root.setBackgroundColor(0xff0a1018.toInt());return}
  jobs.launch{
   val bmp=withContext(Dispatchers.IO){runCatching{Winter.image(this@MainActivity,s.wallpaper,1600)}.getOrNull()}
   if(bmp!=null){
    val d=android.graphics.drawable.BitmapDrawable(resources,bmp)
    d.setColorFilter(Color.argb(ui.getInt("dim",40)*255/100,0,0,0),PorterDuff.Mode.SRC_ATOP)
    root.background=d
   }
  }
 }
 private fun refresh(){
  if(!::start.isInitialized)return
  val running=SessionState.status.value.running
  start.text=if(running)"End session" else if(!Settings.canDrawOverlays(this))"Allow floating Lens" else "Start session"
  note.text=if(running)SessionState.status.value.message else if(!Settings.canDrawOverlays(this))"Allow Lens to draw arrows over the board." else "Screen analysis runs on this phone."
 }
 override fun onResume(){super.onResume();refresh();Edition.resume(this)}
 private fun begin(){
  if(Edition.pro(this)&&!Edition.valid()){Edition.resume(this);return}
  if(SessionState.status.value.running){stopService(Intent(this,ScreenCaptureService::class.java));start.postDelayed({refresh()},500);return}
  if(!Settings.canDrawOverlays(this)){startActivity(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION,android.net.Uri.parse("package:$packageName")));return}
  if(Build.VERSION.SDK_INT>=33&&checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS)!=0){requestPermissions(arrayOf(android.Manifest.permission.POST_NOTIFICATIONS),2);return}
  val pm=getSystemService(MediaProjectionManager::class.java)
  startActivityForResult(if(Build.VERSION.SDK_INT>=34)pm.createScreenCaptureIntent(MediaProjectionConfig.createConfigForDefaultDisplay()) else pm.createScreenCaptureIntent(),1)
 }
 override fun onRequestPermissionsResult(code:Int,permissions:Array<out String>,results:IntArray){super.onRequestPermissionsResult(code,permissions,results);if(code==2&&results.firstOrNull()==0)begin() else note.text="Enable notifications for the stop control."}
 override fun onActivityResult(code:Int,result:Int,data:Intent?){
  super.onActivityResult(code,result,data);if(result!=RESULT_OK||data==null)return
  if(code==1){startForegroundService(Intent(this,ScreenCaptureService::class.java).putExtra("resultCode",result).putExtra("data",data));moveTaskToBack(true);return}
  val uri=data.data?:return
  if(code==4)jobs.launch(Dispatchers.IO){contentResolver.openOutputStream(uri)?.use{out->assets.open("ChessLens-source.zip").use{it.copyTo(out)}}}
  if(code==7||code==8)runCatching{contentResolver.takePersistableUriPermission(uri,Intent.FLAG_GRANT_READ_URI_PERMISSION);jobs.launch{repo.update{if(code==7)it.copy(wallpaper=uri.toString()) else it.copy(mascot=uri.toString())};render(repo.flow.first())}}
 }
 override fun onDestroy(){jobs.cancel();super.onDestroy()}
}
