package com.roudaki.reader
import android.content.Context
import android.graphics.*
import android.graphics.pdf.PdfRenderer
import android.view.MotionEvent
import android.view.View
import kotlin.math.*

class ReaderSurface(ctx:Context):View(ctx){
 private val ink=Paint(3).apply{color=Color.BLACK;textSize=23f;typeface=Typeface.create("serif",0)}
 private val pale=Paint(3).apply{color=0x66555555}
 private val strong=Paint(3).apply{color=0xbb333333}
 private var renderer:PdfRenderer?=null
 private var bitmap:Bitmap?=null
 private var chunks=listOf<String>()
 private var count=1
 private var page=0
 private var zoom=1f
 private var dx=0f
 private var dy=0f
 private var key=""
 private var scrub=false
 private var pinching=false
 private var map=false
 private var dist=0f
 private var baseZoom=1f
 private var oldX=0f
 private var oldY=0f
 private val pref get()=context.getSharedPreferences("positions",0)
 fun setPdf(r:PdfRenderer,k:String){renderer=r;key=k;count=r.pageCount.coerceAtLeast(1);restore();renderPage();invalidate()}
 fun setText(s:String,k:String){key=k;chunks=s.replace("\r","").split("\n").chunked(38).map{it.joinToString("\n")}.ifEmpty{listOf("")};count=chunks.size;restore();invalidate()}
 private fun restore(){page=pref.getInt(key+"p",0).coerceIn(0,count-1);zoom=pref.getFloat(key+"z",1f).coerceIn(1f,5f);dx=pref.getFloat(key+"x",0f);dy=pref.getFloat(key+"y",0f)}
 private fun save(){pref.edit().putInt(key+"p",page).putFloat(key+"z",zoom).putFloat(key+"x",dx).putFloat(key+"y",dy).apply()}
 private fun renderPage(){val r=renderer?:return;try{val p=r.openPage(page);val scale=min(width.toFloat()/p.width,height.toFloat()/p.height).coerceAtLeast(.1f);val w=(p.width*scale).toInt().coerceAtLeast(1);val h=(p.height*scale).toInt().coerceAtLeast(1);bitmap?.recycle();bitmap=Bitmap.createBitmap(w,h,Bitmap.Config.ARGB_8888);p.render(bitmap!!,null,null,PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY);p.close()}catch(_:Exception){}}
 override fun onSizeChanged(w:Int,h:Int,ow:Int,oh:Int){if(renderer!=null)renderPage()}
 override fun onDraw(c:Canvas){c.drawColor(0xfffaf8f1.toInt());val sv=c.save();c.translate(dx,dy);c.scale(zoom,zoom)
  val b=bitmap
  if(b!=null)c.drawBitmap(b,(width-b.width)/2f,(height-b.height)/2f,ink)else if(chunks.isNotEmpty()){var y=48f;chunks.getOrNull(page).orEmpty().split("\n").forEach{line->val words=line.split(Regex("\\s+"));var part="";words.forEach{w->val test=if(part.isEmpty())w else "$part $w";if(ink.measureText(test)>width-74&&part.isNotEmpty()){c.drawText(part,25f,y,ink);y+=32;part=w}else part=test};if(part.isNotEmpty()){c.drawText(part,25f,y,ink);y+=32}}}
  c.restoreToCount(sv);controls(c)
  if(map&&pinching&&zoom>1.01f){val x=width-88f;val y=height-62f;c.drawRect(x,y,x+76,y+50,strong);c.drawRect(x+8,y+7,x+68,y+43,Paint().apply{color=Color.WHITE});c.drawRect(x+25,y+15,x+48,y+35,strong)}
 }
 private fun controls(c:Canvas){val x=width-25f;val a=height*.32f;val b=height*.68f;c.drawCircle(x,a,14f,pale);c.drawLine(x-6,a+2,x,a-5,ink);c.drawLine(x,a-5,x+6,a+2,ink);c.drawRoundRect(x-4,a+24,x+4,b-24,4f,4f,pale);val yy=a+24+(b-a-48)*page.toFloat()/(count-1).coerceAtLeast(1);c.drawCircle(x,yy,7f,strong);c.drawCircle(x,b,14f,pale);c.drawLine(x-6,b-2,x,b+5,ink);c.drawLine(x,b+5,x+6,b-2,ink)}
 override fun onTouchEvent(e:MotionEvent):Boolean{when(e.actionMasked){
  MotionEvent.ACTION_DOWN->{oldX=e.x;oldY=e.y;scrub=e.x>width-52&&e.y>height*.32&&e.y<height*.68;if(e.x>width-52&&!scrub){if(e.y<height*.32)movePage(-1)else if(e.y>height*.68)movePage(1)};invalidate();return true}
  MotionEvent.ACTION_POINTER_DOWN->{if(e.pointerCount>=2){dist=distance(e);baseZoom=zoom;pinching=true;map=true;invalidate()};return true}
  MotionEvent.ACTION_MOVE->{if(e.pointerCount>=2){val d=distance(e);if(dist>0)zoom=(baseZoom*d/dist).coerceIn(1f,5f);pinching=true;map=true}else if(scrub){val q=((e.y-height*.32f)/(height*.36f)).coerceIn(0f,1f);setPage((q*(count-1)).roundToInt())}else if(zoom>1f){dx+=e.x-oldX;dy+=e.y-oldY};oldX=e.x;oldY=e.y;invalidate();return true}
  MotionEvent.ACTION_POINTER_UP->{save();return true}
  MotionEvent.ACTION_UP,MotionEvent.ACTION_CANCEL->{if(!scrub&&!pinching&&e.x<width-52){if(e.x<width*.38f)movePage(-1)else if(e.x>width*.62f)movePage(1)};save();scrub=false;pinching=false;map=false;invalidate();return true}
 };return true}
 private fun distance(e:MotionEvent)=hypot(e.getX(0)-e.getX(1),e.getY(0)-e.getY(1))
 private fun movePage(d:Int)=setPage((page+d).coerceIn(0,count-1))
 private fun setPage(p:Int){if(p!=page){page=p;if(renderer!=null)renderPage();save();invalidate()}}
}
