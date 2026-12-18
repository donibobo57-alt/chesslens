package com.chesslens

import android.content.Context
import android.content.res.ColorStateList
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.RippleDrawable
import android.app.AlertDialog
import android.graphics.*
import android.view.*
import android.widget.*
import kotlin.math.*
import kotlinx.coroutines.*

class ChessOverlayView(context: Context) : View(context) {
    var board: RectF? = null
    var settings = LensSettings()
    var candidates = emptyList<Candidate>()
    var playingMove=false
    fun preview(move:Candidate?) {
        playingMove=move!=null
        candidates=listOfNotNull(move)
        invalidate()
    }
    var cleanCapture=false
    private val paint=Paint(Paint.ANTI_ALIAS_FLAG).apply {strokeCap=Paint.Cap.ROUND;strokeJoin=Paint.Join.ROUND}
    private val shape=Path()
    private val gold get()=settings.accent
    private val ink=Color.rgb(31,26,21)
    private fun stroke(c:Canvas,color:Int,alpha:Int,width:Float,edge:Float) {
        paint.style=Paint.Style.STROKE
        paint.strokeWidth=width+edge*2;paint.color=ink;paint.alpha=alpha;c.drawPath(shape,paint)
        paint.strokeWidth=width;paint.color=color;paint.alpha=alpha;c.drawPath(shape,paint)
    }
    override fun onDraw(canvas:Canvas){
        super.onDraw(canvas)
        val r=board ?: return
        val cell=r.width()/8
        if(cell<=0f)return
        paint.style=Paint.Style.STROKE
        paint.strokeWidth=max(1f,cell*.012f)
        if(settings.grid && !cleanCapture){
            paint.color=ink;paint.alpha=130
            for(i in 1..7){
                canvas.drawLine(r.left+i*cell,r.top,r.left+i*cell,r.bottom,paint)
                canvas.drawLine(r.left,r.top+i*cell,r.right,r.top+i*cell,paint)
            }
        }
        if(settings.outline && !cleanCapture){
            val inset=cell*.012f
            paint.color=gold;paint.strokeWidth=inset*2
            canvas.drawRect(r.left+inset,r.top+inset,r.right-inset,r.bottom-inset,paint)
        }
        if(candidates.isEmpty())return
        fun center(square:String):PointF {
            val index=ChessRules.index(square).let {if(settings.boardBlack)63-it else it}
            return PointF(r.left+(index%8+.5f)*cell,r.top+(index/8+.5f)*cell)
        }
        for(rank in candidates.indices.reversed()){
            val move=candidates[rank].move
            val a=center(move.take(2));val b=center(move.substring(2,4))
            val color=when(rank){0->if(playingMove)0xffffc442.toInt() else gold;candidates.lastIndex->Color.rgb(255,106,96);else->Color.rgb(92,173,255)}
            val alpha=if(rank==0)255 else 195
            val edge=cell*.014f
            if((0 until rank).none{candidates[it].move.take(2)==move.take(2)}){
                shape.rewind()
                for(i in 0..3){
                    val sx=if(i%2==0)cell else -cell
                    val sy=if(i<2)cell else -cell
                    val x=a.x+sx*.435f;val y=a.y+sy*.435f
                    shape.moveTo(x-sx*.15f,y);shape.lineTo(x-sx*.076f,y)
                    shape.quadTo(x,y,x,y-sy*.076f);shape.lineTo(x,y-sy*.15f)
                }
                stroke(canvas,color,alpha,cell*.038f,edge)
            }
            val dx=b.x-a.x;val dy=b.y-a.y
            val distance=hypot(dx,dy)
            if(distance<cell*.9f)continue
            val weight=if(rank==0)1f else .78f
            val width=if(playingMove)cell*.10f else (settings.thickness*1.35f).coerceIn(.038f*cell,.14f*cell)*weight
            val head=(.17f*cell+width*.62f)*weight
            val radius=cell*.345f
            paint.style=Paint.Style.FILL;paint.color=color;paint.alpha=alpha/4
            canvas.drawCircle(b.x,b.y,radius,paint)
            shape.rewind();shape.addCircle(b.x,b.y,radius,Path.Direction.CW)
            stroke(canvas,color,alpha,cell*.024f,edge*.62f)
            val start=cell*.31f;val tip=distance-cell*.045f
            val neck=tip-head;val half=width/2;val wing=max(head*.65f,half*1.85f)
            canvas.save();canvas.translate(a.x,a.y)
            canvas.rotate(Math.toDegrees(atan2(dy,dx).toDouble()).toFloat())
            shape.rewind();shape.moveTo(start,-half);shape.lineTo(neck,-half)
            shape.lineTo(neck,-wing);shape.lineTo(tip,0f);shape.lineTo(neck,wing)
            shape.lineTo(neck,half);shape.lineTo(start,half);shape.quadTo(start-width,0f,start,-half);shape.close()
            paint.color=ink;paint.alpha=alpha;paint.style=Paint.Style.FILL_AND_STROKE
            paint.strokeWidth=edge*3;canvas.drawPath(shape,paint)
            paint.color=color;paint.alpha=alpha;paint.strokeWidth=edge*.8f;canvas.drawPath(shape,paint)
            canvas.restore()
        }
        val first=candidates.first()
        val label=listOfNotNull(if(settings.evaluation)first.score.takeIf{it.isNotEmpty()} else null).joinToString("   ·   ")
        if(label.isEmpty())return
        paint.textSize=(cell*.235f).coerceIn(18f,46f);paint.style=Paint.Style.FILL
        val pad=paint.textSize*.52f;val h=paint.textSize+pad*1.45f
        val y=when{r.top>=h+pad->r.top-h-pad*.6f;height-r.bottom>=h+pad->r.bottom+pad*.6f;else->r.top+pad*.35f}
        val x=r.left+pad*.35f
        paint.color=ink;canvas.drawRoundRect(x,y,x+paint.measureText(label)+pad*2,y+h,pad*.7f,pad*.7f,paint)
        paint.color=gold;canvas.drawText(label,x+pad,y+(h-paint.ascent()-paint.descent())/2,paint)
    }
}
class BoardCalibrator(context: Context, initial: RectF, private val done: (RectF)->Unit, private val cancel: ()->Unit) : View(context) {
    val rect = RectF(initial)
    private val paint=Paint(Paint.ANTI_ALIAS_FLAG)
    private var mode=0; private var lastX=0f; private var lastY=0f
    private var bottomInset=0
    private val contentBottom:Int get()=(height-bottomInset).coerceAtLeast(0)
    var hasDrawn=false;private set
    init { setWillNotDraw(false);visibility=VISIBLE;alpha=1f }
    private fun fitRectangle() {
        if(width<=0 || contentBottom<=170)return
        val limit=min(width.toFloat(),contentBottom-170f)
        val size=rect.width().takeIf { it.isFinite() && it>0 }?.coerceIn(min(160f,limit),limit) ?: limit*.8f
        val left=rect.left.takeIf { it.isFinite() }?.coerceIn(0f,width-size) ?: (width-size)/2
        val top=rect.top.takeIf { it.isFinite() }?.coerceIn(0f,contentBottom-170-size) ?: 0f
        rect.set(left,top,left+size,top+size)
    }
    override fun onSizeChanged(w:Int,h:Int,oldw:Int,oldh:Int) {
        super.onSizeChanged(w,h,oldw,oldh);fitRectangle();invalidate()
    }
    override fun onApplyWindowInsets(insets:WindowInsets):WindowInsets {
        bottomInset=insets.systemWindowInsetBottom
        fitRectangle();invalidate()
        return super.onApplyWindowInsets(insets)
    }
    override fun onDraw(c: Canvas) {
        if(width<=0 || height<=0)return
        hasDrawn=true
        c.drawColor(Color.argb(25,0,0,0)); paint.color=Color.rgb(239,187,112); paint.style=Paint.Style.STROKE; paint.strokeWidth=3f
        c.drawRect(rect,paint)
        for(i in 1..7) { c.drawLine(rect.left+i*rect.width()/8,rect.top,rect.left+i*rect.width()/8,rect.bottom,paint); c.drawLine(rect.left,rect.top+i*rect.height()/8,rect.right,rect.top+i*rect.height()/8,paint) }
        paint.style=Paint.Style.FILL
        for(p in listOf(PointF(rect.left,rect.top),PointF(rect.right,rect.bottom))) c.drawCircle(p.x,p.y,22f,paint)
        paint.color=Color.rgb(31,26,21); c.drawRect(0f,contentBottom-160f,width.toFloat(),contentBottom.toFloat(),paint)
        paint.color=Color.WHITE; paint.textSize=30f
        c.drawText("Fit all 64 squares • drag corners / center",18f,contentBottom-112f,paint)
        c.drawText("Cancel",30f,contentBottom-45f,paint)
        paint.color=Color.rgb(239,187,112); c.drawText("Use rectangle ✓",width-250f,contentBottom-45f,paint)
    }
    override fun onTouchEvent(e: MotionEvent): Boolean {
        when(e.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                lastX=e.x; lastY=e.y
                if(e.y>contentBottom-95) { mode=3; return true }
                mode = when { hypot(e.x-rect.right,e.y-rect.bottom)<80 -> 2; hypot(e.x-rect.left,e.y-rect.top)<80 -> 1; rect.contains(e.x,e.y) -> 0; else -> -1 }
            }
            MotionEvent.ACTION_MOVE -> {
                if(mode==0) { rect.offset(e.x-lastX,e.y-lastY); rect.offset(if(rect.left<0)-rect.left else if(rect.right>width)width-rect.right else 0f,if(rect.top<0)-rect.top else if(rect.bottom>contentBottom-170)contentBottom-170-rect.bottom else 0f) }
                if(mode==1) { val maxSize=min(rect.right,rect.bottom); val size=max(rect.right-e.x,rect.bottom-e.y).coerceIn(160f,maxSize.coerceAtLeast(160f)); rect.left=rect.right-size; rect.top=rect.bottom-size }
                if(mode==2) { val maxSize=min(width-rect.left,contentBottom-170-rect.top).coerceAtLeast(160f); val size=max(e.x-rect.left,e.y-rect.top).coerceIn(160f,maxSize); rect.right=rect.left+size; rect.bottom=rect.top+size }
                lastX=e.x;lastY=e.y;invalidate()
            }
            MotionEvent.ACTION_UP -> if(mode==3 && e.y>contentBottom-95) { if(e.x>width/2)done(RectF(rect)) else cancel() }
        }; return true
    }
}
/** Bulle ronde : image nette dans un cercle, anneau de la couleur du thème. */
class RoundBubble(context:Context):Button(context) {
    var ring=0xff91e3cc.toInt()
    private val fill=Paint(Paint.ANTI_ALIAS_FLAG).apply{color=Color.argb(0xD0,12,15,22)}
    private val edge=Paint(Paint.ANTI_ALIAS_FLAG).apply{style=Paint.Style.STROKE}
    private val badge=Paint(Paint.ANTI_ALIAS_FLAG).apply{color=Color.argb(0xEE,12,15,22)}
    private val caption=Paint(Paint.ANTI_ALIAS_FLAG).apply{color=Color.WHITE;textAlign=Paint.Align.CENTER;typeface=Typeface.create("sans-serif-medium",Typeface.BOLD)}
    private val box=RectF()
    private fun dp(v:Int)=(v*resources.displayMetrics.density).toInt()
    override fun onMeasure(w:Int,h:Int) {
        val icon=compoundDrawables[0]
        val side=max(icon?.bounds?.width() ?: 0,dp(36))+dp(12)
        setMeasuredDimension(side,side)
    }
    override fun onDraw(c:Canvas) {
        val cx=width/2f;val cy=height/2f
        val r=min(width,height)/2f-dp(2)
        val k=if(isPressed).9f else 1f
        c.save();c.scale(k,k,cx,cy)
        c.drawCircle(cx,cy,r,fill)
        val d=compoundDrawables[0]
        if(d!=null){c.save();c.translate(cx-d.bounds.width()/2f,cy-d.bounds.height()/2f);d.draw(c);c.restore()}
        edge.color=ring;edge.strokeWidth=dp(2).toFloat()
        c.drawCircle(cx,cy,r,edge)
        val t=text?.toString().orEmpty()
        if(t.isNotEmpty() && t!="Lens" && t!="Done") {
            val s=t.take(6)
            caption.textSize=dp(9).toFloat()
            val bw=caption.measureText(s)+dp(10);val bh=dp(14).toFloat()
            val bx=cx-bw/2;val by=height-bh-dp(1)
            box.set(bx,by,bx+bw,by+bh)
            c.drawRoundRect(box,bh/2,bh/2,badge)
            edge.strokeWidth=dp(1).toFloat();c.drawRoundRect(box,bh/2,bh/2,edge)
            c.drawText(s,cx,by+bh/2+caption.textSize*.35f,caption)
        }
        c.restore()
    }
}
/** Wrap the panel to its contents, while retaining a real scroll limit on small screens. */
class ControlScroll(context:Context):ScrollView(context) {
    var maxPanelHeight=Int.MAX_VALUE
    override fun onMeasure(widthSpec:Int,heightSpec:Int) {
        val limit=maxPanelHeight
        val available=if(MeasureSpec.getMode(heightSpec)==MeasureSpec.UNSPECIFIED)limit else minOf(limit,MeasureSpec.getSize(heightSpec))
        super.onMeasure(widthSpec,MeasureSpec.makeMeasureSpec(available,MeasureSpec.AT_MOST))
    }
}
class FloatingControlView(context:Context):LinearLayout(context) {
    private var accent=0xff91e3cc.toInt()
    private val muted=Color.rgb(196,193,184)
    private val styled=mutableListOf<Triple<Button,Boolean,Boolean>>()
    private fun skin(b:Button,primary:Boolean,danger:Boolean) {
        val fill=GradientDrawable().apply {
            setColor(if(primary)Color.argb(0xD0,Color.red(accent),Color.green(accent),Color.blue(accent)) else if(danger)Color.argb(0xCC,58,32,34) else Color.argb(0xCC,26,30,40))
            cornerRadius=dp(16).toFloat()
            setStroke(max(2,dp(1)+1),accent)
        }
        b.background=RippleDrawable(ColorStateList.valueOf(0x33ffffff),fill,null)
    }
    private fun restyle() { styled.forEach { (b,p,d)->if(b.tag!="plain")skin(b,p,d) } }
    private fun dp(value:Int)=(value*resources.displayMetrics.density).toInt()
    private fun shape(color:Int,radius:Int=12)=GradientDrawable().apply {
        setColor(color);cornerRadius=dp(radius).toFloat();if(color!=accent)setStroke(1,Color.argb(46,255,255,255))
    }
    fun button(label:String,primary:Boolean=false,danger:Boolean=false,action:()->Unit):Button = Button(context).apply {
        text=label;isAllCaps=false;textSize=13f;typeface=Typeface.create("sans-serif-medium",Typeface.NORMAL)
        minWidth=0;minimumWidth=0;minHeight=dp(48);minimumHeight=dp(48)
        gravity=Gravity.CENTER;setPadding(dp(6),dp(6),dp(6),dp(6))
        setTextColor(if(danger)Color.rgb(255,172,166) else if(primary)Color.rgb(41,30,16) else Color.rgb(246,242,233))
        skin(this,primary,danger);styled.add(Triple(this,primary,danger))
        stateListAnimator=null
        setOnClickListener { action() }
    }
    private val mascot=WinterIcon()
    val bubble=RoundBubble(context).apply {
        text="Lens";background=null;isAllCaps=false
        mascot.setBounds(0,0,dp(38),dp(38))
        setCompoundDrawables(mascot,null,null,null)
        contentDescription="Open ChessLens controls. Drag to move."
    }
    private val menuIcon=WinterIcon()
    val panel=LinearLayout(context).apply {
        orientation=VERTICAL;setPadding(dp(12),0,dp(12),dp(12));visibility=GONE
    }
    private val heading=TextView(context).apply {
        text="ChessLens";textSize=16f;setTextColor(Color.WHITE)
        typeface=Typeface.create("sans-serif",Typeface.BOLD);maxLines=1
        ellipsize=android.text.TextUtils.TruncateAt.END
    }
    val status=TextView(context).apply {
        setTextColor(Color.rgb(226,230,236));textSize=12f;maxLines=1
        ellipsize=android.text.TextUtils.TruncateAt.END
    }
    val dismissButton=button("×"){}.apply {
        contentDescription="Close menu";textSize=23f;background=null;tag="plain"
    }
    val header=LinearLayout(context).apply {
        orientation=HORIZONTAL;gravity=Gravity.CENTER_VERTICAL;visibility=GONE
        setPadding(dp(16),0,dp(4),0)
        addView(ImageView(context).apply {setImageDrawable(menuIcon)},LayoutParams(dp(32),dp(32)))
        val titles=LinearLayout(context).apply {orientation=VERTICAL;addView(heading);addView(status)}
        addView(titles,LayoutParams(0,-2,1f).apply{leftMargin=dp(12)})
        addView(dismissButton,LayoutParams(dp(48),dp(48)))
    }
    var wall:Bitmap?=null
        set(value){field=value;invalidate()}
    private val imagePaint=Paint(Paint.FILTER_BITMAP_FLAG)
    private val dest=RectF()
    private val card=RectF()
    private val clip=Path()
    private val outline=Paint(Paint.ANTI_ALIAS_FLAG).apply{style=Paint.Style.STROKE}
    override fun dispatchDraw(canvas:Canvas){
        if(scroll.visibility==VISIBLE){
            val radius=dp(22).toFloat();val edge=max(2,dp(1)+1).toFloat()
            card.set(edge/2,edge/2,width-edge/2,height-edge/2)
            clip.rewind();clip.addRoundRect(card,radius,radius,Path.Direction.CW)
            canvas.save();canvas.clipPath(clip)
            canvas.drawColor(Color.argb(0xE6,10,12,18))
            wall?.let { image ->
                val k=max(width.toFloat()/image.width,height.toFloat()/image.height)
                val w=image.width*k;val h=image.height*k
                val x=(width-w)*.5f;val y=(height-h)*.38f
                dest.set(x,y,x+w,y+h)
                canvas.drawBitmap(image,null,dest,imagePaint)
                canvas.drawColor(0x9e080b12.toInt())
            }
            canvas.restore()
            outline.color=accent;outline.strokeWidth=edge
            canvas.drawRoundRect(card,radius,radius,outline)
        }
        super.dispatchDraw(canvas)
    }
    var pauseButton:Button?=null
    val eloLabel=TextView(context).apply { textSize=13f;setTextColor(Color.WHITE);setPadding(0,dp(12),0,dp(2)) }
    val eloSlider=SeekBar(context).apply { max=30;progressTintList=ColorStateList.valueOf(accent);thumbTintList=ColorStateList.valueOf(accent);minimumHeight=dp(48) }
    val club=Switch(context).apply { text="Club mode";textSize=14f;setTextColor(Color.WHITE);minHeight=dp(48) }
    val unlimited=Switch(context).apply { text="Unlimited strength";textSize=14f;setTextColor(Color.WHITE);minHeight=dp(48);thumbTintList=ColorStateList(arrayOf(intArrayOf(android.R.attr.state_checked),intArrayOf()),intArrayOf(accent,muted)) }
    val scroll:ControlScroll=ControlScroll(context).apply {
        visibility=GONE;isFillViewport=true;isVerticalScrollBarEnabled=false;overScrollMode=View.OVER_SCROLL_NEVER
        addView(panel,FrameLayout.LayoutParams(LayoutParams.MATCH_PARENT,LayoutParams.WRAP_CONTENT))
    }
    init {
        orientation=VERTICAL
        addView(bubble,LayoutParams(LayoutParams.WRAP_CONTENT,LayoutParams.WRAP_CONTENT))
        val menuWidth=minOf(dp(288),resources.displayMetrics.widthPixels)
        addView(scroll,LayoutParams(menuWidth,LayoutParams.WRAP_CONTENT).apply { topMargin=dp(8) })
        addView(header,1,LayoutParams(-1,dp(52)))
    }
    override fun onConfigurationChanged(config:android.content.res.Configuration) {
        super.onConfigurationChanged(config)
        if(scroll.visibility!=VISIBLE) scroll.layoutParams=scroll.layoutParams.apply { width=minOf(dp(288),resources.displayMetrics.widthPixels) }
        requestLayout()
    }
    private var frameStep=0
    // A small activity mark changes real pixels outside the board on static displays.
    fun requestFrame() {
        frameStep=(frameStep+1)%5
        val mark=android.graphics.drawable.GradientDrawable().apply {
            shape=android.graphics.drawable.GradientDrawable.OVAL
            setColor(accent)
            val x=dp(7);val y=dp(18+frameStep*2)
            setBounds(x,y,x+dp(3),y+dp(3))
        }
        bubble.overlay.clear()
        bubble.overlay.add(mark)
        bubble.invalidate()
    }
    var mode=""
    fun setStatus(message:String,paused:Boolean) {
        mascot.thinking=message=="Analyzing" || message.contains("Scanning")
        menuIcon.thinking=mascot.thinking
        if(scroll.visibility!=VISIBLE && mode.isNotEmpty()) {
            val label=when {
                message.contains("rematch") || message.contains("New 10 Min") || message.contains("below the result") -> "Replay"
                message.contains("waiting for a new board") -> "Next"
                message.startsWith("Autoplay in ") -> message.removePrefix("Autoplay in ")
                message=="Opponent to move" -> "Their turn"
                message=="Analyzing" -> "Thinking"
                message.contains("waiting for board update") -> "Verifying"
                message.contains("waiting for game focus") -> "Focus"
                message.startsWith("Reading ") || message.startsWith("Unclear squares") -> "Pieces"
                message.contains("confirming board") || message.contains("Scanning") || message.contains("Looking for") || message.contains("waiting for the board") -> "Scan"
                else -> mode
            }
            if(bubble.text!=label)bubble.text=label
        }
        val title=if(mode.isNotEmpty() && scroll.visibility==VISIBLE)"Auto Play paused" else sessionTitle(message)
        if(heading.text!=title)heading.text=title
        val detail=when {
            mode.isNotEmpty() && scroll.visibility==VISIBLE -> "Close this menu to continue"
            message.startsWith("Looking for") -> "Show the full board"
            message.startsWith("Autoplay • ") -> message.substringAfter(" • ").replaceFirstChar { it.uppercase() }
            message==title || message in listOf("Position detected","Opponent to move","Analyzing","Scanning board") -> ""
            else -> message
        }
        status.visibility=if(detail.isBlank())GONE else VISIBLE
        if(status.text!=detail)status.text=detail
        val pauseLabel=if(paused)"Resume" else "Pause"
        if(pauseButton?.text!=pauseLabel)pauseButton?.text=pauseLabel
    }
    fun theme(s:LensSettings,frames:List<Bitmap>?=null) {
        accent=s.accent
        menuIcon.motion=s.motion
        if(frames!=null)menuIcon.frames=frames
        menuIcon.invalidateSelf()
        mascot.motion=s.motion
        if(frames!=null)mascot.frames=frames
        mascot.setBounds(0,0,dp(s.iconSize),dp(s.iconSize))
        bubble.setCompoundDrawables(mascot,null,null,null)
        bubble.setTextColor(accent)
        if(Color.luminance(accent)<.17f)bubble.setTextColor(Color.WHITE)
        bubble.ring=accent;restyle();bubble.invalidate();invalidate()
        heading.setTextColor(if(Color.luminance(accent)<.17f)Color.WHITE else accent)
        eloSlider.progressTintList=ColorStateList.valueOf(accent)
        eloSlider.thumbTintList=ColorStateList.valueOf(accent)
        unlimited.thumbTintList=ColorStateList(arrayOf(intArrayOf(android.R.attr.state_checked),intArrayOf()),intArrayOf(accent,muted))
        club.thumbTintList=unlimited.thumbTintList
    }
    fun setExpanded(expanded:Boolean) {
        bubble.visibility=if(expanded)GONE else VISIBLE
        header.visibility=if(expanded)VISIBLE else GONE
        bubble.text=mode.ifEmpty { "Lens" }
        panel.visibility=if(expanded)VISIBLE else GONE
        scroll.visibility=panel.visibility
        if(expanded){bubble.overlay.clear();setStatus(SessionState.status.value.message,pauseButton?.text=="Resume")}
        bubble.contentDescription=if(expanded)"Close ChessLens controls. Drag to move." else "Open ChessLens controls. Drag to move."
        animate().cancel()
        translationY=0f
        invalidate()
        if(!expanded)scroll.scrollTo(0,0)
        requestLayout()
    }
    fun action(label:String,primary:Boolean=false,danger:Boolean=false,action:()->Unit):Button {
        val button=button(label,primary,danger,action)
        panel.addView(button,LayoutParams(-1,-2).apply { topMargin=dp(8) });return button
    }
    fun row(first:Button,second:Button,third:Button?=null) {
        val row=LinearLayout(context).apply { orientation=HORIZONTAL }
        row.addView(first,LayoutParams(0,-2,1f).apply { rightMargin=dp(4) })
        row.addView(second,LayoutParams(0,-2,1f).apply { leftMargin=dp(4) })
        if(third!=null)row.addView(third,LayoutParams(0,-2,1f).apply{leftMargin=dp(8)})
        panel.addView(row,LayoutParams(-1,-2).apply { topMargin=dp(6) })
    }
}
/** Window owner; lifetime is bound to ScreenCaptureService. */
class OverlayService(private val context: Context, private val command: (String)->Unit) {
    private val wm=context.getSystemService(WindowManager::class.java)
    val board=ChessOverlayView(context)
    val controls=FloatingControlView(context)
    private val themeScope=CoroutineScope(SupervisorJob()+Dispatchers.Main.immediate)
    private var avatarJob:Job?=null
    private var lastAvatar:String?=null
    private var wallJob:Job?=null
    private var wallpaper:String?=null
    private var savedX=0
    private var savedY=0
    private var calibration: BoardCalibrator? = null
    private val calibrationHandler=android.os.Handler(android.os.Looper.getMainLooper())
    private var calibrationWatchdog:Runnable?=null
    private var dialog:android.app.Dialog?=null
    val modalOpen:Boolean get()=dialog?.isShowing==true
    private var updatingSettings=false
    private var currentSettings=LensSettings()
    private lateinit var outlineControl:Button
    private lateinit var opacityControl:Button
    private var draggingControl=false
    private var menuMoved=false
    private var menuX=0
    private var menuY=0
    private val restoreControls=Runnable { controls.alpha=1f }
    private lateinit var playerControl:Button
    private lateinit var nextControl:Button
    private lateinit var playControl:Button
    private lateinit var nightControl:Button
    val menuOpen get()=controls.scroll.visibility==View.VISIBLE
    fun playState(enabled:Boolean,waiting:Boolean=false,night:Boolean=false) {
        board.cleanCapture=enabled;board.invalidate()
        nightControl.visibility=if(enabled)View.GONE else View.VISIBLE
        controls.mode=if(!enabled)"" else if(night)"Night" else "Auto"
        controls.keepScreenOn=enabled
        if(!enabled)controls.bubble.overlay.clear()
        playControl.text=if(night)"Stop Night" else if(waiting)"Cancel" else if(enabled)"Stop Auto" else "Auto Play"
        controls.bubble.text=if(menuOpen)"Done" else if(night)"Night" else if(waiting)"Waiting" else if(enabled)"Auto" else "Lens"
    }
    private val baseFlags=WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS
    private fun params(w:Int,h:Int,flags:Int)=WindowManager.LayoutParams(w,h,WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,flags,PixelFormat.TRANSLUCENT).apply {
        gravity=Gravity.TOP or Gravity.LEFT
        layoutInDisplayCutoutMode=WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
    }
    private val boardParams=params(-1,-1,baseFlags or WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE).apply { alpha=.65f }
    private val controlsParams=params(-2,-2,baseFlags and WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS.inv()).apply { x=12; y=65 }
    init {
        wm.addView(board,boardParams);wm.addView(controls,controlsParams)
        controls.status.setOnClickListener { choose("Session status",listOf(SessionState.status.value.message,"Close")){ } }
        playControl=controls.button("Auto Play") { collapse();command("autoplay") }
        nextControl=controls.button("Find board",primary=true) { collapse();command("next") }
        val pause=controls.button("Pause") { command("pause") };controls.pauseButton=pause
        controls.dismissButton.setOnClickListener { collapse() }
        var hx=0f;var hy=0f;var hsx=0;var hsy=0
        controls.header.setOnTouchListener { _,e ->
            when(e.actionMasked) {
                MotionEvent.ACTION_DOWN -> { hx=e.rawX;hy=e.rawY;hsx=controlsParams.x;hsy=controlsParams.y;draggingControl=true }
                MotionEvent.ACTION_MOVE -> {
                    menuMoved=true
                    menuX=hsx+(e.rawX-hx).toInt();menuY=hsy+(e.rawY-hy).toInt()
                    controlsParams.x=menuX;controlsParams.y=menuY
                    clampControls(force=true)
                }
                MotionEvent.ACTION_UP,MotionEvent.ACTION_CANCEL -> draggingControl=false
            };true
        }
        controls.panel.addView(TextView(context).apply{text="ChessLens Human 1.0";textSize=18f;setTextColor(Color.WHITE);setTypeface(null,Typeface.BOLD)})
        controls.panel.addView(MistakeLevel(context){command("humanRefresh")},LinearLayout.LayoutParams(-1,-2))
        controls.row(playControl,pause,controls.button("End",danger=true) { command("stop") }.apply {contentDescription="End session"})
        playerControl=controls.button("White") {
            choose("Your side",listOf("White · at the bottom","Black · at the bottom")) { if((it==1)!=currentSettings.black)command("flip") }
        }
        val setup=controls.button("Board") {
            collapse();choose("Board setup",listOf("Select board manually","Confirm turn & position","Find board automatically","Saved themes & manual setup")) {
                command(listOf("calibrate","confirm","rescan","theme")[it])
            }
        }

        nightControl=controls.button("Auto Night") { collapse();command("night") }
        val advanced=LinearLayout(context).apply { orientation=LinearLayout.VERTICAL;visibility=View.GONE }
        val settingsButton=controls.button("More") { }
        settingsButton.setOnClickListener {
            val show=advanced.visibility!=View.VISIBLE
            advanced.visibility=if(show)View.VISIBLE else View.GONE
            settingsButton.text=if(show)"Less" else "More"
            if(show) {
                advanced.addOnLayoutChangeListener(object:View.OnLayoutChangeListener {
                    override fun onLayoutChange(v:View,l:Int,t:Int,r:Int,b:Int,ol:Int,ot:Int,or:Int,ob:Int) {
                        v.removeOnLayoutChangeListener(this)
                        if(menuOpen && v.visibility==View.VISIBLE)
                            controls.scroll.smoothScrollTo(0,(t-settingsButton.height).coerceAtLeast(0))
                    }
                })
            } else controls.scroll.scrollTo(0,0)
        }
        controls.row(nextControl,setup,settingsButton)
        controls.action("Toggle evaluation"){command("evalToggle")}
        advanced.addView(playerControl,LinearLayout.LayoutParams(-1,-2))
        advanced.addView(controls.club)
        controls.club.setOnCheckedChangeListener { _,checked->if(!updatingSettings)command("club:$checked") }
        advanced.addView(controls.eloLabel);advanced.addView(controls.eloSlider);advanced.addView(controls.unlimited)
        fun extra(label:String,action:()->Unit):Button {
            val button=controls.button(label,action=action)
            advanced.addView(button,LinearLayout.LayoutParams(-1,-2).apply { topMargin=(8*context.resources.displayMetrics.density).toInt() })
            return button
        }
        controls.eloSlider.setOnSeekBarChangeListener(object:SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(bar:SeekBar?,value:Int,fromUser:Boolean) {
                if(fromUser) { controls.eloLabel.text="Elo ${1350+value*50}";command("elo:${1350+value*50}") }
            }
            override fun onStartTrackingTouch(bar:SeekBar?) { }
            override fun onStopTrackingTouch(bar:SeekBar?) { }
        })
        controls.unlimited.setOnCheckedChangeListener { _,checked->if(!updatingSettings)command("unlimited:$checked") }
        outlineControl=extra("Show board outline") { command("outline") }
        opacityControl=extra("Hint opacity · 40%") { command("opacity") }
        controls.panel.addView(advanced)
        controls.bubble.setOnClickListener {
            restoreControlAlpha()
            if(menuOpen)collapse() else {
                savedX=controlsParams.x;savedY=controlsParams.y
                controls.setExpanded(true)
                clampControls(true)
                if(currentSettings.motion) {
                    val rise=24*context.resources.displayMetrics.density
                    controls.alpha=0f;controls.translationY=rise
                    controls.animate().alpha(1f).translationY(0f).setDuration(200).setInterpolator(android.view.animation.DecelerateInterpolator()).start()
                }
            }
        }
        controls.addOnLayoutChangeListener { _,left,top,right,bottom,oldLeft,oldTop,oldRight,oldBottom ->
            if(right-left!=oldRight-oldLeft || bottom-top!=oldBottom-oldTop)clampControls()
        }
        controls.setOnApplyWindowInsetsListener { _, insets ->
            controls.post { clampControls() }
            insets
        }
        val slop=max(ViewConfiguration.get(context).scaledTouchSlop,(10*context.resources.displayMetrics.density).roundToInt())
        var downX=0f;var downY=0f;var startX=0;var startY=0;var moved=false
        controls.bubble.setOnTouchListener { view,e ->
            when(e.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    restoreControlAlpha();draggingControl=true
                    downX=e.rawX;downY=e.rawY;startX=controlsParams.x;startY=controlsParams.y;moved=false
                    view.isPressed=true
                }
                MotionEvent.ACTION_MOVE -> {
                    val dx=e.rawX-downX;val dy=e.rawY-downY
                    if(!moved && hypot(dx,dy)>slop) { moved=true;view.isPressed=false }
                    if(moved && !menuOpen) {
                        controlsParams.x=startX+dx.toInt();controlsParams.y=startY+dy.toInt()
                        clampControls(force=true)
                    }
                }
                MotionEvent.ACTION_UP -> {
                    draggingControl=false;view.isPressed=false;restoreControlAlpha()
                    if(!moved)view.performClick() else clampControls()
                }
                MotionEvent.ACTION_CANCEL -> { draggingControl=false;view.isPressed=false;restoreControlAlpha();clampControls() }
            };true
        }
    }
    private fun clampControls(force:Boolean=false) {
        if(!controls.isAttachedToWindow)return
        val metrics=context.resources.displayMetrics
        val minY=controls.rootWindowInsets?.systemWindowInsetTop ?: 0
        val bottomInset=controls.rootWindowInsets?.systemWindowInsetBottom ?: 0
        val left=controls.rootWindowInsets?.systemWindowInsetLeft ?: 0
        val right=metrics.widthPixels-(controls.rootWindowInsets?.systemWindowInsetRight ?: 0)
        val bottom=metrics.heightPixels-bottomInset
        val r=board.board
        val density=metrics.density
        val width=(right-left).coerceAtLeast(1)
        if(menuOpen) {
            val margin=(12*density).toInt()
            val w=min((300*density).toInt(),width-2*margin).coerceAtLeast(1)
            val maxH=((bottom-minY)*.62f).toInt().coerceAtLeast((220*density).toInt())
            val limit=(maxH-(52*density).toInt()).coerceAtLeast(1)
            if(controls.scroll.maxPanelHeight!=limit) {
                controls.scroll.maxPanelHeight=limit;controls.scroll.requestLayout()
            }
            if(controls.scroll.layoutParams.width!=-1 || controls.scroll.layoutParams.height!=-2)
                controls.scroll.layoutParams=LinearLayout.LayoutParams(-1,-2)
            val h=if(controls.height>0)controls.height else maxH
            val nx=if(menuMoved)menuX.coerceIn(left,max(left,right-w)) else right-w-margin
            val ny=if(menuMoved)menuY.coerceIn(minY,max(minY,bottom-h)) else (bottom-h-(24*density).toInt()).coerceAtLeast(minY)
            if(menuMoved){menuX=nx;menuY=ny}
            if(force || controlsParams.x!=nx || controlsParams.y!=ny || controlsParams.width!=w || controlsParams.height!=-2) {
                controlsParams.x=nx;controlsParams.y=ny;controlsParams.width=w;controlsParams.height=-2
                wm.updateViewLayout(controls,controlsParams)
            }
            return
        }
        val w=controls.bubble.measuredWidth
        val h=controls.bubble.measuredHeight
        val x=controlsParams.x.coerceIn(left,max(left,right-w))
        var y=controlsParams.y.coerceIn(minY,max(minY,bottom-h))
        if(r!=null && !draggingControl && x<r.right && x+w>r.left && y<r.bottom && y+h>r.top) {
            y=if(bottom-r.bottom>=h)max(minY,bottom-h) else minY
        }
        if(force || x!=controlsParams.x || y!=controlsParams.y || controlsParams.width!=-2) {
            controlsParams.width=-2;controlsParams.height=-2;controlsParams.x=x;controlsParams.y=y
            wm.updateViewLayout(controls,controlsParams)
        }
    }
    private fun restoreControlAlpha() {
        controls.removeCallbacks(restoreControls);controls.alpha=1f
    }
    fun collapse() {
        restoreControlAlpha()
        if(!menuOpen)return
        controls.setExpanded(false)
        controls.background=null
        controlsParams.x=savedX;controlsParams.y=savedY
        clampControls(true)
        controls.post { dock();controls.requestFrame() }
    }
    fun settings(s:LensSettings) {
        updatingSettings=true;currentSettings=s
        controls.theme(s)
        if(wallpaper!=s.wallpaper){
            wallpaper=s.wallpaper
            wallJob?.cancel()
            controls.wall=null
            if(s.wallpaper.isNotEmpty())wallJob=themeScope.launch {
                val bitmap=withContext(Dispatchers.IO) { runCatching { Winter.image(context,s.wallpaper,1600) }.getOrNull() }
                if(wallpaper==s.wallpaper)controls.wall=bitmap
            }
        }
        playControl.setTextColor(if(Color.luminance(s.accent)<.17f)Color.WHITE else s.accent)
        nextControl.setTextColor(if(Color.luminance(s.accent)>.2f)Color.BLACK else Color.WHITE)
        if(lastAvatar!=s.mascot) {
            lastAvatar=s.mascot;avatarJob?.cancel()
            avatarJob=themeScope.launch {
                val icons=withContext(Dispatchers.IO){runCatching { Winter.avatar(context,s.mascot) }.getOrDefault(emptyList())}
                controls.theme(currentSettings,icons)
            }
        }
        board.settings=s;boardParams.alpha=s.opacity.coerceIn(.45f,.75f);wm.updateViewLayout(board,boardParams);board.invalidate()
        controls.club.visibility=View.GONE
        controls.club.isChecked=s.club
        controls.club.text=if(s.club)"Club · ${s.style.title} · ≤${s.botSearch().elo}" else "Club mode"
        controls.eloLabel.text=if(s.unlimited)"Full strength" else "Strength · ${s.elo}"
        controls.eloSlider.progress=(s.elo-1350)/50;controls.eloSlider.isEnabled=!s.unlimited && s.engineVersion>=11
        controls.unlimited.text=if(s.club)"Unlimited outside Club" else "Unlimited strength"
        controls.unlimited.isEnabled=s.engineVersion>=11
        controls.unlimited.isChecked=s.unlimited
        playerControl.text="Side · ${if(s.black)"Black" else "White"}"
        outlineControl.text=if(s.outline)"Hide board outline" else "Show board outline"
        opacityControl.text="Hint opacity · ${(s.opacity*100).toInt()}%"
        updatingSettings=false
    }
    fun occludes(rect:RectF):Boolean {
        val xy=IntArray(2);controls.getLocationOnScreen(xy)
        return controls.visibility==View.VISIBLE && RectF.intersects(rect,RectF(xy[0].toFloat(),xy[1].toFloat(),(xy[0]+controls.width).toFloat(),(xy[1]+controls.height).toFloat()))
    }
    fun choose(title:String,items:List<String>,selected:(Int)->Unit) {
        collapse();dialog?.dismiss()
        val d=AlertDialog.Builder(context).setTitle(title).setItems(items.toTypedArray()) { _,i->selected(i) }.setNegativeButton("Cancel",null).create()
        dialog=d;d.window?.setType(WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY);d.show()
    }
    fun input(title:String,message:String,initial:String,submit:(String)->Unit) {
        collapse();dialog?.dismiss()
        val edit=EditText(context).apply { setText(initial);setSingleLine(false);setSelectAllOnFocus(false) }
        val d=AlertDialog.Builder(context).setTitle(title).setMessage(message).setView(edit).setPositiveButton("Confirm",null).setNegativeButton("Cancel",null).create()
        dialog=d;d.window?.setType(WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY);d.show()
        d.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener {
            try { submit(edit.text.toString().trim());d.dismiss() }
            catch(e:IllegalArgumentException) { edit.error=e.message ?: "Check the position" }
        }
    }
    fun nextLabel(label:String) {
        val short=when(label){"Rescan board"->"Rescan";"Retry recognition"->"Retry";"Confirm turn"->"Turn";else->label}
        nextControl.contentDescription=label
        if(nextControl.text!=short)nextControl.text=short
    }
    fun positionSetup(pieces:CharArray,blackBottom:Boolean,onCancel:()->Unit,submit:(String)->Unit) {
        collapse();dialog?.dismiss()
        fun px(n:Int)=(n*context.resources.displayMetrics.density).toInt()
        val d=android.app.Dialog(context,android.R.style.Theme_Material_Dialog_NoActionBar)
        val box=LinearLayout(context).apply {
            orientation=LinearLayout.VERTICAL;setPadding(px(16),px(14),px(16),px(10))
            background=GradientDrawable().apply{setColor(0xff14201f.toInt());cornerRadius=px(22).toFloat()}
        }
        var handled=false
        val info=TextView(context).apply{setTextColor(0xffbad1ca.toInt());textSize=14f;text="White starts. Choose who moves next.";setPadding(0,px(4),0,px(12))}
        box.addView(TextView(context).apply{text="Whose move?";textSize=20f;setTextColor(Color.WHITE);setTypeface(null,Typeface.BOLD)})
        box.addView(info)
        val row=LinearLayout(context)
        for(black in listOf(false,true)){
            val name=if(black)"Black" else "White"
            val button=controls.button(name+(if(black==blackBottom)" · Bottom" else "")){
                val fen=runCatching{PositionSetup.fen(pieces,black,"","-")}.getOrNull()
                if(fen==null)info.text="Check the board or try the other side."
                else{handled=true;d.dismiss();submit(fen)}
            }
            button.setTextColor(if(black)Color.WHITE else Color.BLACK)
            button.backgroundTintList=ColorStateList.valueOf(if(black)0xff39484b.toInt() else 0xffeff8f5.toInt())
            button.textSize=16f
            row.addView(button,LinearLayout.LayoutParams(0,px(54),1f).apply{if(black)leftMargin=px(8)})
        }
        box.addView(row)
        val links=LinearLayout(context)
        links.addView(controls.button("Special rights"){handled=true;d.dismiss();controls.post{detailedPosition(pieces,blackBottom,onCancel,submit)}},LinearLayout.LayoutParams(0,-2,1f))
        links.addView(controls.button("Later"){d.dismiss()},LinearLayout.LayoutParams(0,-2,1f).apply{leftMargin=px(8)})
        box.addView(links,LinearLayout.LayoutParams(-1,-2).apply{topMargin=px(8)})
        d.setContentView(box)
        d.setOnDismissListener{if(!handled)onCancel()}
        d.window?.apply{
            setType(WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY)
            setBackgroundDrawableResource(android.R.color.transparent)
            clearFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND)
            addFlags(WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL)
            setGravity(if((board.board?.centerY()?:0f)>context.resources.displayMetrics.heightPixels/2)Gravity.TOP else Gravity.BOTTOM)
        }
        dialog=d;d.show();d.window?.setLayout(minOf(px(366),context.resources.displayMetrics.widthPixels-px(16)),-2)
    }
    private fun detailedPosition(pieces:CharArray,blackBottom:Boolean,onCancel:()->Unit,submit:(String)->Unit) {
        collapse();dialog?.dismiss()
        val body=LinearLayout(context).apply { orientation=LinearLayout.VERTICAL;setPadding(24,8,24,8) }
        fun label(text:String)=TextView(context).apply { this.text=text;body.addView(this) }
        label("Check the pieces below. Choose whose turn it is and confirm the remaining rights.")
        body.addView(PositionPreviewView(context,pieces,blackBottom),LinearLayout.LayoutParams(-1,-2))
        val turns=RadioGroup(context)
        val white=RadioButton(context).apply { id=View.generateViewId();text="White to move" }
        val black=RadioButton(context).apply { id=View.generateViewId();text="Black to move" }
        turns.addView(white);turns.addView(black);body.addView(turns)
        label("Select only castling rights that remain (king and rook have never moved):")
        val rights=PositionSetup.castlingOptions(pieces).map { r -> r to CheckBox(context).apply {
            text=when(r) { 'K'->"White kingside";'Q'->"White queenside";'k'->"Black kingside";else->"Black queenside" };body.addView(this)
        } }
        label("Last move was a two-square pawn move? Select its landing square, otherwise None.")
        val ep=Spinner(context);body.addView(ep);var epTargets=listOf("-")
        turns.setOnCheckedChangeListener { _,id ->
            epTargets=listOf("-")+PositionSetup.enPassantOptions(pieces,id==black.id)
            ep.adapter=ArrayAdapter(context,android.R.layout.simple_spinner_dropdown_item,epTargets.map { if(it=="-")"None" else "Pawn to ${it[0]}${if(id==black.id)4 else 5}" })
        }
        ep.adapter=ArrayAdapter(context,android.R.layout.simple_spinner_dropdown_item,listOf("Choose turn first"))
        label("Confirming starts fresh move/draw counters. Earlier repetitions are unavailable. If any piece is wrong, cancel and use Board setup → Saved themes.")
        val error=label("")
        val scroll=ScrollView(context).apply { addView(body) }
        val d=AlertDialog.Builder(context).setTitle("Whose turn is it?").setView(scroll).setPositiveButton("Use this position",null).setNegativeButton("Cancel",null).create()
        var confirmed=false
        d.setOnDismissListener { if(!confirmed)onCancel() }
        dialog=d;d.window?.setType(WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY);d.show()
        d.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener {
            try {
                require(turns.checkedRadioButtonId!=-1) { "Select White or Black to move" }
                val fen=PositionSetup.fen(pieces,turns.checkedRadioButtonId==black.id,rights.filter { it.second.isChecked }.map { it.first }.joinToString(""),epTargets[ep.selectedItemPosition.coerceAtLeast(0)])
                confirmed=true;submit(fen);d.dismiss()
            } catch(e:IllegalArgumentException) { error.text=e.message }
        }
    }
    fun teachPieces(image:Bitmap,blackBottom:Boolean,submit:(Map<Int,Char>?,(String?)->Unit)->Unit) {
        collapse();dialog?.dismiss()
        val body=LinearLayout(context).apply { orientation=LinearLayout.VERTICAL;setPadding(16,8,16,8) }
        body.addView(TextView(context).apply { text="If this frozen image shows every piece on its original square, tap All at start. Otherwise select each visible piece type and tap one example, plus an empty square and both kings. Uppercase labels are White." })
        val selector=Spinner(context);body.addView(selector)
        val labels=listOf("Empty","White pawn","White knight","White bishop","White rook","White queen","White king","Black pawn","Black knight","Black bishop","Black rook","Black queen","Black king")
        val codes=".PNBRQKpnbrqk"
        selector.adapter=ArrayAdapter(context,android.R.layout.simple_spinner_dropdown_item,labels)
        val preview=BoardSampleView(context,image,blackBottom);body.addView(preview,LinearLayout.LayoutParams(-1,-2))
        val status=TextView(context);body.addView(status)
        preview.changed={status.text="Selected: "+preview.samples.values.distinct().joinToString(" ")}
        selector.onItemSelectedListener=object:AdapterView.OnItemSelectedListener {
            override fun onItemSelected(parent:AdapterView<*>?,view:View?,position:Int,id:Long) { preview.selected=codes[position] }
            override fun onNothingSelected(parent:AdapterView<*>?) { }
        }
        val scroll=ScrollView(context).apply { addView(body) }
        val d=AlertDialog.Builder(context).setTitle("Teach this piece theme once").setView(scroll).setPositiveButton("Save samples",null).setNeutralButton("All at start",null).setNegativeButton("Cancel",null).create()
        dialog=d;d.window?.setType(WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY);d.setOnDismissListener { image.recycle() };d.show()
        fun save(samples:Map<Int,Char>?) {
            d.setCancelable(false)
            listOf(-1,-2,-3).forEach { d.getButton(it).isEnabled=false }
            status.text="Checking samples…"
            submit(samples) { problem ->
                if(d.isShowing) {
                    if(problem==null)d.dismiss() else { status.text=problem;d.setCancelable(true);listOf(-1,-2,-3).forEach { d.getButton(it).isEnabled=true } }
                }
            }
        }
        d.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener { save(preview.samples.toMap()) }
        d.getButton(AlertDialog.BUTTON_NEUTRAL).setOnClickListener { save(null) }
    }
    fun moveForReplay() {
        if(!controls.isAttachedToWindow || draggingControl || menuOpen || modalOpen)return
        val screen=context.resources.displayMetrics
        val inset=(12*screen.density).toInt()
        controlsParams.x=if(controlsParams.x < screen.widthPixels/2)
            (screen.widthPixels-controls.width-inset).coerceAtLeast(0) else inset
        controlsParams.y=if(controlsParams.y < screen.heightPixels/2)screen.heightPixels else 0
        clampControls(force=true)
    }
    fun dock() { clampControls() }
    fun showArrow(region:RectF,move:Candidate) {
        if(!board.isAttachedToWindow)return
        board.board=RectF(region)
        board.visibility=View.VISIBLE
        board.alpha=1f
        if(boardParams.alpha!=.75f){boardParams.alpha=.75f;wm.updateViewLayout(board,boardParams)}
        board.preview(move)
        board.postInvalidateOnAnimation()
    }
    // Only the hint layer is rasterized. No screen pixels enter this mask.
    fun hintMask(region:RectF):IntArray {
        val bitmap=Bitmap.createBitmap(256,256,Bitmap.Config.ARGB_8888)
        return try {
            val canvas=Canvas(bitmap)
            canvas.scale(256f/region.width(),256f/region.height())
            canvas.translate(-region.left,-region.top)
            board.draw(canvas)
            IntArray(65536).also { bitmap.getPixels(it,0,256,0,0,256,256) }
        } finally { bitmap.recycle() }
    }
    fun showCapture() { restoreControlAlpha();if(calibration==null) { board.visibility=View.VISIBLE;controls.visibility=View.VISIBLE } }
    fun resetLayout() {
        dialog?.dismiss()
        if(calibration!=null)dismissCalibration()
        collapse()
        board.board=null
        board.invalidate()
        controls.post { if(controls.isAttachedToWindow)clampControls(true) }
    }
    private fun dismissCalibration() {
        calibrationWatchdog?.let { calibrationHandler.removeCallbacks(it) };calibrationWatchdog=null
        val old=calibration;calibration=null
        try { if(old!=null)wm.removeViewImmediate(old) }
        catch(e:Exception) { android.util.Log.w("ChessLens","Calibration removal failed",e) }
        finally { showCapture() }
    }
    fun calibrate(width:Int,height:Int,complete:(RectF)->Unit,failed:(String)->Unit) {
        val existing=calibration
        if(existing!=null && existing.isAttachedToWindow && existing.hasDrawn) {
            existing.visibility=View.VISIBLE;existing.alpha=1f;existing.invalidate();return
        }
        if(existing!=null)dismissCalibration()
        try {
            val w=if(width>0)width else context.resources.displayMetrics.widthPixels
            val h=if(height>0)height else context.resources.displayMetrics.heightPixels
            require(w>=160 && h>330) { "Display dimensions are not ready" }
            val size=min(w.toFloat(),(h-240f)*.8f)
            val initial=board.board?.let { RectF(it) } ?: RectF((w-size)/2,(h-size)/2,(w+size)/2,(h+size)/2)
            val v=BoardCalibrator(context,initial,{ r ->
                dismissCalibration();board.board=r;complete(r)
            },{ dismissCalibration();command("cancelCalibration") })
            fun fail(reason:String) {
                if(calibration!==v)return
                android.util.Log.w("ChessLens",reason)
                dismissCalibration();failed(reason)
            }
            v.addOnAttachStateChangeListener(object:View.OnAttachStateChangeListener {
                override fun onViewAttachedToWindow(view:View) { view.requestApplyInsets();view.requestLayout();view.postInvalidateOnAnimation() }
                override fun onViewDetachedFromWindow(view:View) { fail("Calibration window detached. Try again.") }
            })
            val layout=params(w,h,WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or WindowManager.LayoutParams.FLAG_HARDWARE_ACCELERATED).apply {
                x=0;y=0;alpha=1f
                if(android.os.Build.VERSION.SDK_INT>=30) {
                    setFitInsetsTypes(0)
                    layoutInDisplayCutoutMode=WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
                }
            }
            calibration=v
            wm.addView(v,layout)
            // Hide existing overlays only after WindowManager accepts the calibration window.
            board.visibility=View.GONE;controls.visibility=View.GONE
            v.visibility=View.VISIBLE;v.alpha=1f;v.requestLayout();v.postInvalidateOnAnimation()
            calibrationWatchdog=Runnable {
                if(calibration===v && (!v.isAttachedToWindow || v.width<=0 || v.height<=0 || !v.hasDrawn || !v.isShown || v.alpha<=0f))
                    fail("Calibration window could not be displayed. Check overlay permission and try again.")
            }.also { calibrationHandler.postDelayed(it,1000) }
        } catch(e:Exception) {
            android.util.Log.e("ChessLens","Calibration attachment failed",e)
            dismissCalibration();failed("Calibration could not open: ${e.message ?: e.javaClass.simpleName}")
        }
    }
    fun close() {
        controls.wall=null
        themeScope.cancel();controls.animate().cancel()
        calibrationWatchdog?.let { calibrationHandler.removeCallbacks(it) };calibrationWatchdog=null
        val calibrationToRemove=calibration;calibration=null
        controls.removeCallbacks(restoreControls);dialog?.dismiss();dialog=null
        listOfNotNull(calibrationToRemove,controls,board).forEach { runCatching { wm.removeViewImmediate(it) } }
    }
}