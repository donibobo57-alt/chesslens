package com.chesslens

import android.content.Context
import android.graphics.*
import android.graphics.drawable.*
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.SystemClock
import kotlin.math.*

/** A short silent loop is sampled once, never during frame recognition. */
object Winter {
    fun image(c:Context,uri:String,maxSide:Int):Bitmap {
        val src=ImageDecoder.createSource(c.contentResolver,Uri.parse(uri))
        return ImageDecoder.decodeBitmap(src){ decoder,info,_ ->
            val w=info.size.width;val h=info.size.height
            val ratio=min(1f,maxSide.toFloat()/max(w,h))
            decoder.setTargetSize(max(1,(w*ratio).roundToInt()),max(1,(h*ratio).roundToInt()))
            decoder.allocator=ImageDecoder.ALLOCATOR_SOFTWARE
        }
    }
    private fun crop(b:Bitmap):Bitmap {
        val size=min(b.width,b.height)
        return Bitmap.createScaledBitmap(Bitmap.createBitmap(b,(b.width-size)/2,(b.height-size)/2,size,size),min(size,256),min(size,256),true)
    }
    fun avatar(c:Context,uri:String):List<Bitmap> {
        if(uri.isEmpty())return emptyList()
        val u=Uri.parse(uri)
        if(c.contentResolver.getType(u)?.startsWith("video/")!=true)return listOf(crop(image(c,uri,768)))
        val reader=MediaMetadataRetriever()
        try {
            reader.setDataSource(c,u)
            val ms=(reader.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L).coerceIn(1,3000)
            return (0L until ms step 125L).mapNotNull { t ->
                reader.getScaledFrameAtTime(t*1000,MediaMetadataRetriever.OPTION_CLOSEST,256,256)?.let(::crop)
            }.also { require(it.isNotEmpty()) }
        }finally{reader.release()}
    }
}
class WinterIcon:Drawable() {
    var frames:List<Bitmap> = emptyList()
    var motion=true
    var thinking=false
    private val p=Paint().apply{ color=Color.WHITE;isFilterBitmap=true;isAntiAlias=true }
    private val disc=Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private val cat=listOf(
        "          ####      ",
        "         ######     ",
        "        ##    ##    ",
        "       ##      ##   ",
        "      ##   ###  ##  ",
        "     ##########  ## ",
        "    ############ ## ",
        "   ##          ##   ",
        "   ##############   ",
        "   ##          ##   ",
        "  ##            ##  ",
        "  #              #  ",
        "  #              #  ",
        "###              ###",
        "  #      ##      #  ",
        "###     #  #     ###",
        "   ##          ##   ",
        "     ##########     ",
        "    ###      ###    ",
        "    # #      # #    ")
    override fun draw(c:Canvas){
        val t=if(motion)SystemClock.uptimeMillis() else 0L
        val list=frames
        if(list.isNotEmpty()) {
            val bmp=list[((t/125)%list.size).toInt()]
            val sh=BitmapShader(bmp,Shader.TileMode.CLAMP,Shader.TileMode.CLAMP)
            val m=Matrix();m.setScale(bounds.width().toFloat()/bmp.width,bounds.height().toFloat()/bmp.height);m.postTranslate(bounds.left.toFloat(),bounds.top.toFloat())
            sh.setLocalMatrix(m);disc.shader=sh
            c.drawCircle(bounds.exactCenterX(),bounds.exactCenterY(),min(bounds.width(),bounds.height())/2f,disc)
        } else {
            val scale=max(1,bounds.width()/22)
            c.save()
            c.translate(bounds.exactCenterX()-10*scale,bounds.exactCenterY()-10*scale+if(t%1600>800)scale.toFloat() else 0f)
            c.scale(scale.toFloat(),scale.toFloat())
            fun pixel(x:Int,y:Int,w:Int=1,h:Int=1){c.drawRect(x.toFloat(),y.toFloat(),(x+w).toFloat(),(y+h).toFloat(),p)}
            cat.forEachIndexed { y,row->row.forEachIndexed{x,v->if(v=='#')pixel(x,y)} }
            pixel(2,6,1,6);pixel(3,7,2);pixel(17,6,1,6);pixel(15,7,2)
            for(x in listOf(6,12))pixel(x,11,2,if(t%3400>3190)1 else 2)
            if(thinking)repeat(3){if(!motion || t/320%3>=it)pixel(it*2,3)}
            c.restore()
        }
        if(motion && (list.size!=1))scheduleSelf(pulse,t+125)
    }
    private val pulse=Runnable{invalidateSelf()}
    override fun setAlpha(alpha:Int){p.alpha=alpha}
    override fun setColorFilter(filter:ColorFilter?){p.colorFilter=filter}
    @Deprecated("Drawable opacity") override fun getOpacity()=PixelFormat.TRANSLUCENT
}
