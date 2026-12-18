package com.chesslens
import android.app.*
import android.content.*
import android.content.res.ColorStateList
import android.graphics.*
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.RippleDrawable
import android.media.projection.*
import android.os.*
import android.provider.Settings
import android.transition.TransitionManager
import android.view.*
import android.widget.*
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.first
import org.json.JSONObject
import java.io.File
import java.lang.reflect.Modifier
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Suppress("DEPRECATION")
class MainActivity: Activity(){
 private val jobs=CoroutineScope(SupervisorJob()+Dispatchers.Main)
 private val repo by lazy { SettingsRepository(this) }
 private lateinit var page:LinearLayout
 private lateinit var start:Button
 private lateinit var note:TextView
 private fun dp(i:Int)=(i*resources.displayMetrics.density).toInt()
 private val palette=listOf(
  "Lagon" to 0xff66e6ca.toInt(),"Iris" to 0xffbea4ff.toInt(),"Braise" to 0xffffab7b.toInt(),"Glacier" to 0xff85cbff.toInt(),
  "Rose" to 0xffff8fb8.toInt(),"Citron" to 0xfff2e26b.toInt(),"Menthe" to 0xff9bf08a.toInt(),"Corail" to 0xffff7b7b.toInt(),
  "Violet" to 0xffa96bff.toInt(),"Turquoise" to 0xff4fd8e8.toInt(),"Or" to 0xffe8b85a.toInt(),"Blanc" to 0xffe8eef5.toInt())
 private val fonts=listOf("Normale" to "","Fine" to "sans-serif-light","Condensée" to "sans-serif-condensed","Serif" to "serif","Mono" to "monospace","Manuscrite" to "casual")
 private val themePrefs by lazy { getSharedPreferences("palette",0) }
 private val themeIndex get()=themePrefs.getInt("choice",0).coerceIn(0,palette.size-1)
 private val ui by lazy { getSharedPreferences("ui",0) }
 private var cur:LensSettings?=null
 private val open=mutableSetOf<String>()
 private val night=0xff0a1018.toInt()
 private val ink=0xfff2f5f8.toInt()
 private val muted=0xff8d98a6.toInt()
 private val blue get()=themePrefs.getInt("custom",0).let{ if(it!=0) it else palette[themeIndex].second }
 private fun soft(a:Int)=Color.argb(a,Color.red(blue),Color.green(blue),Color.blue(blue))
 private fun motion()=ui.getBoolean("motion",true)
 private fun toast(t:String)=Toast.makeText(this,t,Toast.LENGTH_SHORT).show()
 private fun face(heavy:Boolean=false):Typeface{
  val fam=ui.getString("font","") ?: ""
  return if(fam.isEmpty()) Typeface.create(if(heavy)"sans-serif-medium" else "sans-serif",if(heavy)Typeface.BOLD else Typeface.NORMAL)
  else Typeface.create(fam,if(heavy)Typeface.BOLD else Typeface.NORMAL)
 }
 private fun title()=(ui.getString("title","") ?: "").ifBlank{ if(Edition.pro(this)) "ChessLens Pro" else "ChessLens" }
 private fun redraw(){ jobs.launch{ render(repo.flow.first()) } }
 private fun pick(id:Int){ startActivityForResult(Intent(Intent.ACTION_OPEN_DOCUMENT).setType("image/*").addCategory(Intent.CATEGORY_OPENABLE),id) }
 private fun askTitle(){
  val input=EditText(this).apply{ setText(ui.getString("title","")); setSingleLine(true) }
  AlertDialog.Builder(this).setTitle("Titre de l'app").setView(input)
   .setPositiveButton("OK"){_,_-> ui.edit().putString("title",input.text.toString().trim()).apply(); redraw() }
   .setNegativeButton("Annuler",null).show()
 }
 private fun askFont(){
  AlertDialog.Builder(this).setTitle("Police").setItems(fonts.map{it.first}.toTypedArray()){_,i->ui.edit().putString("font",fonts[i].second).apply();redraw()}
   .setNegativeButton("Annuler",null).show()
 }
 private fun askColor(){
  val input=EditText(this).apply{ setHint("#66E6CA"); setSingleLine(true) }
  AlertDialog.Builder(this).setTitle("Couleur perso (code hex)").setView(input)
   .setPositiveButton("OK"){_,_->
    val c=runCatching{ Color.parseColor(input.text.toString().trim().let{ if(it.startsWith("#")) it else "#"+it }) }.getOrNull()
    if(c!=null){ themePrefs.edit().putInt("custom",c or (0xff shl 24)).apply(); jobs.launch{ repo.update{ it.copy(accent=blue) }; render(repo.flow.first()) } } else toast("Code couleur invalide")
   }
   .setNegativeButton("Annuler",null).show()
 }
 private fun selectTheme(index:Int){
  themePrefs.edit().putInt("choice",index).putInt("custom",0).apply()
  jobs.launch{repo.update{it.copy(accent=blue)};render(repo.flow.first())}
 }

 // ---- Verre transparent ----
 private fun glass(r:Int=24)=GradientDrawable(GradientDrawable.Orientation.TL_BR,intArrayOf(soft(46),Color.argb(78,16,21,30))).apply{cornerRadius=dp(r).toFloat();setStroke(dp(1),soft(80))}
 private fun gradient()=GradientDrawable(GradientDrawable.Orientation.TL_BR,intArrayOf(Color.argb(150,Color.red(blue)/3,Color.green(blue)/3,Color.blue(blue)/3),0x73171f2a,0x6610151e)).apply{cornerRadius=dp(26).toFloat();setStroke(dp(1),soft(100))}
 private fun bg(c:Int,r:Int=18)=GradientDrawable().apply{setColor(c);cornerRadius=dp(r).toFloat()}
 private fun rip(c:Int,r:Int=18)=RippleDrawable(ColorStateList.valueOf(0x33ffffff),bg(c,r),null)
 private fun ghost(r:Int=16)=RippleDrawable(ColorStateList.valueOf(0x33ffffff),GradientDrawable().apply{setColor(Color.argb(38,255,255,255));cornerRadius=dp(r).toFloat();setStroke(dp(1),soft(70))},null)

 /** Applique le style verre aux composants de MistakeLevel sans toucher à son code. */
 private fun skin(v:View){
  when(v){
   is CompoundButton->{
    v.setTextColor(ink);v.typeface=face()
    val st=arrayOf(intArrayOf(android.R.attr.state_checked),intArrayOf())
    if(v is Switch){v.thumbTintList=ColorStateList(st,intArrayOf(blue,muted));v.trackTintList=ColorStateList(st,intArrayOf(soft(110),0xff2a3442.toInt()))}
    else v.buttonTintList=ColorStateList(st,intArrayOf(blue,muted))
   }
   is Button->{v.isAllCaps=false;v.stateListAnimator=null;v.background=ghost();v.setTextColor(ink);v.typeface=face(true)}
   is SeekBar->{v.progressTintList=ColorStateList.valueOf(blue);v.thumbTintList=ColorStateList.valueOf(blue);v.progressBackgroundTintList=ColorStateList.valueOf(0x44ffffff)}
   is TextView->{v.setTextColor(if(v.textSize<=dp(13))muted else ink);v.typeface=face()}
  }
  if(v is ViewGroup)for(i in 0 until v.childCount)skin(v.getChildAt(i))
 }

 private fun label(t:String,size:Float=15f,heavy:Boolean=false)=TextView(this).apply{
  text=t;textSize=size;setTextColor(if(heavy)ink else muted);typeface=face(heavy)
  setLineSpacing(0f,1.12f)
  setPadding(dp(6),dp(6),dp(6),dp(6))
 }
 private fun stack()=LinearLayout(this).apply{orientation=LinearLayout.VERTICAL}
 private fun add(view:View){page.addView(view,LinearLayout.LayoutParams(-1,-2).apply{bottomMargin=dp(12)})}
 private fun button(t:String,primary:Boolean=false,click:()->Unit)=Button(this).apply{
  text=t;isAllCaps=false;stateListAnimator=null;minHeight=dp(if(primary)58 else 50);textSize=if(primary)17f else 15f
  typeface=face(true)
  background=if(primary)rip(blue,20) else ghost()
  setTextColor(if(primary)0xff081a1d.toInt() else ink);setOnClickListener{click()}
 }
 private fun LinearLayout.action(t:String,click:()->Unit){
  addView(button(t,false,click),LinearLayout.LayoutParams(-1,-2).apply{topMargin=dp(10)})
 }
 /** Deux boutons côte à côte, bien espacés. */
 private fun LinearLayout.duo(a:String,fa:()->Unit,b:String,fb:()->Unit){
  addView(LinearLayout(this@MainActivity).apply{
   addView(button(a,false,fa),LinearLayout.LayoutParams(0,-2,1f).apply{marginEnd=dp(6)})
   addView(button(b,false,fb),LinearLayout.LayoutParams(0,-2,1f).apply{marginStart=dp(6)})
  },LinearLayout.LayoutParams(-1,-2).apply{topMargin=dp(10)})
 }
 private fun swatch(name:String,col:Int,on:Boolean,click:()->Unit)=LinearLayout(this).apply{
  orientation=LinearLayout.VERTICAL;gravity=Gravity.CENTER;setPadding(0,dp(6),0,dp(6))
  val dot=View(this@MainActivity).apply{background=GradientDrawable().apply{shape=GradientDrawable.OVAL;setColor(col);if(on)setStroke(dp(3),Color.WHITE) else setStroke(dp(1),0x44ffffff)}}
  addView(dot,LinearLayout.LayoutParams(dp(42),dp(42)))
  addView(TextView(this@MainActivity).apply{text=name;textSize=11f;setTextColor(if(on)ink else muted);typeface=face();gravity=Gravity.CENTER;setPadding(0,dp(6),0,0)})
  setOnClickListener{click()}
 }
 private fun group(t:String,fill:LinearLayout.()->Unit){
  val inner=stack().apply{visibility=if(t in open)View.VISIBLE else View.GONE;setPadding(dp(14),0,dp(14),dp(14));fill()}
  lateinit var head:Button
  head=button(t+if(t in open)"   ⌄" else "   ›"){
   if(motion())TransitionManager.beginDelayedTransition(page)
   val show=t !in open;if(show)open.add(t) else open.remove(t)
   inner.visibility=if(show)View.VISIBLE else View.GONE
   head.text=t+if(show)"   ⌄" else "   ›"
  }.apply{gravity=Gravity.START or Gravity.CENTER_VERTICAL;setPadding(dp(18),0,dp(18),0);background=rip(Color.TRANSPARENT,24)}
  add(stack().apply{background=glass();addView(head);addView(inner)})
 }
 private fun LinearLayout.toggle(t:String,on:Boolean,change:(Boolean)->Unit){
  addView(Switch(this@MainActivity).apply{text=t;textSize=15f;minHeight=dp(52);setTextColor(ink);typeface=face();isChecked=on
   val st=arrayOf(intArrayOf(android.R.attr.state_checked),intArrayOf())
   thumbTintList=ColorStateList(st,intArrayOf(blue,muted))
   trackTintList=ColorStateList(st,intArrayOf(soft(110),0xff2a3442.toInt()))
   setOnCheckedChangeListener{_,v->change(v)}})
 }
 private fun LinearLayout.slider(t:String,v:Int,low:Int,high:Int,step:Int,change:(Int)->Unit){
  val title=label(t+" · "+v);addView(title)
  addView(SeekBar(this@MainActivity).apply{max=(high-low)/step;progress=(v-low)/step;minimumHeight=dp(44)
   progressTintList=ColorStateList.valueOf(blue);thumbTintList=ColorStateList.valueOf(blue)
   progressBackgroundTintList=ColorStateList.valueOf(0x44ffffff)
   setOnSeekBarChangeListener(object:SeekBar.OnSeekBarChangeListener{
    override fun onStartTrackingTouch(bar:SeekBar){}
    override fun onProgressChanged(bar:SeekBar,pos:Int,user:Boolean){title.text=t+" · "+(low+pos*step)}
    override fun onStopTrackingTouch(bar:SeekBar){change(low+bar.progress*step)}
   })
  })
 }
 private fun save(change:(LensSettings)->LensSettings){jobs.launch{repo.update(change)}}

 // ---- Sauvegardes (sans compte) ----
 private fun backupNow(){jobs.launch{val ok=withContext(Dispatchers.IO){Backups.save(this@MainActivity,repo.flow.first(),true)};toast(if(ok)"Sauvegarde créée" else "Déjà à jour");render(repo.flow.first())}}
 private fun askRestore(){
  val list=Backups.files(this)
  if(list.isEmpty()){toast("Aucune sauvegarde pour l'instant");return}
  AlertDialog.Builder(this).setTitle("Restaurer une sauvegarde")
   .setItems(list.map{Backups.label(it)}.toTypedArray()){_,i->
    AlertDialog.Builder(this).setTitle("Restaurer cette version ?").setMessage("Tes réglages actuels seront sauvegardés avant.")
     .setPositiveButton("Restaurer"){_,_->restore(list[i].readText())}.setNegativeButton("Annuler",null).show()
   }.setNegativeButton("Fermer",null).show()
 }
 private fun restore(text:String){jobs.launch{val ok=withContext(Dispatchers.IO){runCatching{Backups.restore(this@MainActivity,repo,text)}.getOrDefault(false)};toast(if(ok)"Réglages restaurés" else "Fichier invalide");render(repo.flow.first())}}

 override fun onCreate(state:Bundle?){
  super.onCreate(state);window.statusBarColor=night;window.navigationBarColor=night
  val root=ScrollView(this).apply{setBackgroundColor(night);isVerticalScrollBarEnabled=false}
  page=stack().apply{setPadding(dp(18),dp(36),dp(18),dp(56))}
  root.addView(page);setContentView(root)
  jobs.launch{repo.migrate();render(repo.flow.first())}
 }
 private fun render(s:LensSettings){
  page.removeAllViews()
  cur=s
  add(label("♞   "+title(),29f,true).apply{setTextColor(blue);setOnClickListener{askTitle()}})

  // Carte Human : les réglages sont cachés derrière un bouton
  add(stack().apply{
   background=gradient();setPadding(dp(18),dp(16),dp(18),dp(16))
   addView(label("Moteur sur l'appareil",13f).apply{setTextColor(blue)})
   addView(label("ChessLens Human 1.0",23f,true))
   addView(label("Analyse de position avec des choix proches d'un humain."))
   val ml=MistakeLevel(this@MainActivity) {}
   val box=stack().apply{
    visibility=if("human" in open)View.VISIBLE else View.GONE
    addView(ml)
    addView(label("Probabilité d'un coup plus faible quand une alternative correcte existe. S'applique aux flèches et au jeu automatique.",13f))
   }
   lateinit var more:Button
   more=button("Réglages Human"+if("human" in open)"   ⌄" else "   ›"){
    if(motion())TransitionManager.beginDelayedTransition(page)
    val show="human" !in open;if(show)open.add("human") else open.remove("human")
    box.visibility=if(show)View.VISIBLE else View.GONE
    more.text="Réglages Human"+if(show)"   ⌄" else "   ›"
   }
   addView(more,LinearLayout.LayoutParams(-1,-2).apply{topMargin=dp(10)})
   addView(box)
   skin(ml);ml.post{skin(ml)}
  })

  note=label("").apply{gravity=Gravity.CENTER};add(note)
  start=button("Démarrer la session",true){begin()};add(start);refresh()
  group("Analyse"){
   toggle("Pleine puissance",s.unlimited){v->save{it.copy(unlimited=v)}}
   slider("Force",s.elo,1350,2850,50){v->save{it.copy(elo=v,unlimited=false)}}
   slider("Profondeur",s.depth,1,20,1){v->save{it.copy(depth=v)}}
   slider("Temps en ms",s.time,100,2000,100){v->save{it.copy(time=v)}}
   slider("Suggestions",s.candidates,1,3,1){v->save{it.copy(candidates=v)}}
   toggle("Évaluation",s.evaluation){v->save{it.copy(evaluation=v)}}
   toggle("Noir en bas",s.boardBlack){v->save{it.copy(black=v,boardBlack=v)}}
  }
  group("Apparence"){
   toggle("Animations",s.motion){v->ui.edit().putBoolean("motion",v).apply();save{it.copy(motion=v)}}
   slider("Opacité des flèches", (s.opacity*100).toInt().coerceIn(45,75),45,75,5){v->save{it.copy(opacity=v/100f)}}
   slider("Épaisseur des flèches",s.thickness.toInt(),2,12,1){v->save{it.copy(thickness=v.toFloat())}}
   toggle("Contour de l'échiquier",s.outline){v->save{it.copy(outline=v)}}
   toggle("Grille",s.grid){v->save{it.copy(grid=v)}}
   slider("Taille de l'icône",s.iconSize,28,64,2){v->save{it.copy(iconSize=v)}}
   slider("Assombrir le fond",ui.getInt("dim",40),0,80,10){v->ui.edit().putInt("dim",v).apply();cur?.let{applyWall(it)}}
   duo("Fond",{pick(7)},"Icône",{pick(8)})
   duo("Titre",{askTitle()},"Police",{askFont()})
   action("Réinitialiser le thème"){ui.edit().remove("title").remove("dim").remove("font").apply();save{it.copy(wallpaper="",mascot="",iconSize=38)};selectTheme(0)}
  }
  group("Couleurs"){
   addView(label("Touche une couleur, ou entre ton propre code.",13f))
   val custom=themePrefs.getInt("custom",0)
   palette.chunked(4).forEachIndexed{r,rowItems->
    addView(LinearLayout(this@MainActivity).apply{
     rowItems.forEachIndexed{j,item->
      val i=r*4+j
      addView(swatch(item.first,item.second,custom==0&&i==themeIndex){selectTheme(i)},LinearLayout.LayoutParams(0,-2,1f))
     }
    })
   }
   addView(LinearLayout(this@MainActivity).apply{
    addView(swatch("Perso",if(custom!=0)custom else 0xff2a3442.toInt(),custom!=0){askColor()},LinearLayout.LayoutParams(0,-2,1f))
    addView(View(this@MainActivity),LinearLayout.LayoutParams(0,1,3f))
   })
   action("Entrer un code couleur"){askColor()}
  }
  group("Sauvegardes"){
   addView(label("Tes réglages sont sauvegardés automatiquement sur ce téléphone quand tu quittes l'app. Aucun compte.",13f))
   action("Sauvegarder maintenant"){backupNow()}
   action("Restaurer une sauvegarde"){askRestore()}
   action("Exporter vers un fichier"){startActivityForResult(Intent(Intent.ACTION_CREATE_DOCUMENT).setType("application/json").addCategory(Intent.CATEGORY_OPENABLE).putExtra(Intent.EXTRA_TITLE,"ChessLens-reglages.json"),5)}
   action("Importer un fichier"){startActivityForResult(Intent(Intent.ACTION_OPEN_DOCUMENT).setType("*/*").addCategory(Intent.CATEGORY_OPENABLE),6)}
   action("Partager ou importer des réglages"){ConfigFiles.open(this@MainActivity)}
  }
  group("Aide"){
   addView(label("Démarre une session, puis ouvre un échiquier. Touche Lens pour régler l'échiquier et les pièces. Arrête le partage d'écran depuis la notification."))
   addView(label("L'entraînement contre bot utilise l'accessibilité pour les appuis. Appuie deux fois sur Volume + pour arrêter les coups automatiques."))
   action("Réglages d'accessibilité"){startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))}
   toggle("Promotion en dame",s.queenOnly){v->save{it.copy(queenOnly=v)}}
   if(Edition.pro(this@MainActivity))slider("Limite de parties (0 = illimité)",s.nightLimit,0,50,1){v->save{it.copy(nightLimit=v)}}
   action("Exporter le code source et les licences"){startActivityForResult(Intent(Intent.ACTION_CREATE_DOCUMENT).setType("application/zip").putExtra(Intent.EXTRA_TITLE,"ChessLens-source.zip"),4)}
   addView(label("ChessLens 1.0.5.4, inclut Stockfish 19 sous GPLv3",13f))
  }
  applyWall(s)
 }
 private fun applyWall(s:LensSettings){
  val root=page.parent as? ScrollView ?: return
  if(s.wallpaper.isEmpty()){root.setBackgroundColor(night);return}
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
  start.text=if(running)"Terminer la session" else if(!Settings.canDrawOverlays(this))"Autoriser le Lens flottant" else "Démarrer la session"
  note.text=if(running)SessionState.status.value.message else if(!Settings.canDrawOverlays(this))"Autorise Lens à dessiner les flèches sur l'échiquier." else "L'analyse d'écran se fait sur ce téléphone."
 }
 override fun onResume(){super.onResume();refresh();Edition.resume(this)}
 override fun onStop(){super.onStop();CoroutineScope(Dispatchers.IO).launch{runCatching{Backups.save(applicationContext,repo.flow.first(),false)}}}
 private fun begin(){
  if(Edition.pro(this)&&!Edition.valid()){Edition.resume(this);return}
  if(SessionState.status.value.running){stopService(Intent(this,ScreenCaptureService::class.java));start.postDelayed({refresh()},500);return}
  if(!Settings.canDrawOverlays(this)){startActivity(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION,android.net.Uri.parse("package:$packageName")));return}
  if(Build.VERSION.SDK_INT>=33&&checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS)!=0){requestPermissions(arrayOf(android.Manifest.permission.POST_NOTIFICATIONS),2);return}
  val pm=getSystemService(MediaProjectionManager::class.java)
  startActivityForResult(if(Build.VERSION.SDK_INT>=34)pm.createScreenCaptureIntent(MediaProjectionConfig.createConfigForDefaultDisplay()) else pm.createScreenCaptureIntent(),1)
 }
 override fun onRequestPermissionsResult(code:Int,permissions:Array<out String>,results:IntArray){super.onRequestPermissionsResult(code,permissions,results);if(code==2&&results.firstOrNull()==0)begin() else note.text="Active les notifications pour le bouton d'arrêt."}
 override fun onActivityResult(code:Int,result:Int,data:Intent?){
  super.onActivityResult(code,result,data);if(result!=RESULT_OK||data==null)return
  if(code==1){startForegroundService(Intent(this,ScreenCaptureService::class.java).putExtra("resultCode",result).putExtra("data",data));moveTaskToBack(true);return}
  val uri=data.data?:return
  if(code==4)jobs.launch(Dispatchers.IO){contentResolver.openOutputStream(uri)?.use{out->assets.open("ChessLens-source.zip").use{it.copyTo(out)}}}
  if(code==5)jobs.launch{val ok=withContext(Dispatchers.IO){runCatching{contentResolver.openOutputStream(uri)?.use{it.write(Backups.encode(this@MainActivity,repo.flow.first()).toString(2).toByteArray())}}.isSuccess};toast(if(ok)"Réglages exportés" else "Export impossible")}
  if(code==6)jobs.launch{val t=withContext(Dispatchers.IO){runCatching{contentResolver.openInputStream(uri)?.bufferedReader()?.use{it.readText()}}.getOrNull()};if(t!=null)restore(t) else toast("Fichier illisible")}
  if(code==7||code==8)runCatching{contentResolver.takePersistableUriPermission(uri,Intent.FLAG_GRANT_READ_URI_PERMISSION);jobs.launch{repo.update{if(code==7)it.copy(wallpaper=uri.toString()) else it.copy(mascot=uri.toString())};render(repo.flow.first())}}
 }
 override fun onDestroy(){jobs.cancel();super.onDestroy()}
}

object Backups{
 private const val KEEP=12
 private val prefNames=listOf("palette","ui")
 private fun dir(c:Context)=File(c.filesDir,"backups").also{it.mkdirs()}
 fun files(c:Context):List<File> = dir(c).listFiles{f->f.extension=="json"}?.sortedByDescending{it.name}.orEmpty()
 fun label(f:File):String{
  val n=f.nameWithoutExtension
  val d=runCatching{SimpleDateFormat("yyyyMMdd-HHmmss",Locale.US).parse(n.take(15))}.getOrNull() ?: return n
  val t=SimpleDateFormat("d MMM, HH:mm",Locale.getDefault()).format(d)
  return if(n.endsWith("-m")) t+" (manuelle)" else t
 }
 private fun fields()=LensSettings::class.java.declaredFields.filter{!Modifier.isStatic(it.modifiers)&&!it.isSynthetic}
 fun encode(c:Context,s:LensSettings):JSONObject{
  val set=JSONObject()
  fields().forEach{f->f.isAccessible=true
   when(val v=f.get(s)){is Int,is Long,is Boolean,is String->set.put(f.name,v);is Float->set.put(f.name,v.toDouble());is Double->set.put(f.name,v)}
  }
  val prefs=JSONObject()
  prefNames.forEach{n->val o=JSONObject()
   c.getSharedPreferences(n,0).all.forEach{(k,v)->when(v){is Int,is Long,is Boolean,is String->o.put(k,v);is Float->o.put(k,v.toDouble())}}
   prefs.put(n,o)
  }
  return JSONObject().put("app","ChessLens").put("version",1).put("settings",set).put("prefs",prefs)
 }
 fun save(c:Context,s:LensSettings,manual:Boolean=false):Boolean{
  val body=encode(c,s).toString(2)
  val latest=files(c).firstOrNull()
  if(latest!=null&&runCatching{latest.readText()}.getOrNull()==body)return false
  val stamp=SimpleDateFormat("yyyyMMdd-HHmmss",Locale.US).format(Date())
  val tag=if(manual) "m" else "a"
  File(dir(c),stamp+"-"+tag+".json").writeText(body)
  files(c).drop(KEEP).forEach{it.delete()}
  return true
 }
 private fun merge(s:LensSettings,json:JSONObject):LensSettings{
  val set=json.optJSONObject("settings") ?: return s
  val out=s.copy()
  fields().forEach{f->
   if(!set.has(f.name))return@forEach
   f.isAccessible=true
   runCatching{when(f.type){
    Int::class.javaPrimitiveType->f.setInt(out,set.getInt(f.name))
    Long::class.javaPrimitiveType->f.setLong(out,set.getLong(f.name))
    Boolean::class.javaPrimitiveType->f.setBoolean(out,set.getBoolean(f.name))
    Float::class.javaPrimitiveType->f.setFloat(out,set.getDouble(f.name).toFloat())
    Double::class.javaPrimitiveType->f.setDouble(out,set.getDouble(f.name))
    String::class.java->f.set(out,set.getString(f.name))
   }}
  }
  return out
 }
 suspend fun restore(c:Context,repo:SettingsRepository,text:String):Boolean{
  val json=JSONObject(text)
  if(json.optString("app")!="ChessLens")return false
  save(c,repo.flow.first(),false)
  val prefs=json.optJSONObject("prefs")
  prefNames.forEach{n->
   val o=prefs?.optJSONObject(n) ?: return@forEach
   val e=c.getSharedPreferences(n,0).edit().clear()
   o.keys().forEach{k->when(val v=o.get(k)){is Int->e.putInt(k,v);is Long->e.putLong(k,v);is Boolean->e.putBoolean(k,v);is String->e.putString(k,v);is Double->e.putFloat(k,v.toFloat())}}
   e.apply()
  }
  repo.update{merge(it,json)}
  return true
 }
}
