package com.roudaki.reader
import android.app.Activity
import android.net.Uri
import android.os.Bundle
import android.view.View
import android.view.WindowManager
import android.widget.FrameLayout
import android.widget.Toast
import java.util.zip.ZipInputStream

class ReaderActivity:Activity(){
 private var pdf:android.graphics.pdf.PdfRenderer?=null
 private var fd:android.os.ParcelFileDescriptor?=null
 private lateinit var readerView:ReaderSurface
 override fun onCreate(savedInstanceState:Bundle?){super.onCreate(savedInstanceState);window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);hideBars()
  val uri=intent.data?:run{finish();return};val name=intent.getStringExtra("name")?:"Document";readerView=ReaderSurface(this);setContentView(FrameLayout(this).apply{addView(readerView,FrameLayout.LayoutParams(-1,-1))})
  try{val ext=name.substringAfterLast('.', "").lowercase();if(ext=="pdf"){fd=contentResolver.openFileDescriptor(uri,"r");pdf=android.graphics.pdf.PdfRenderer(fd!!);readerView.setPdf(pdf!!,uri.toString())}else readerView.setText(load(uri,ext),uri.toString())}
  catch(e:Exception){Toast.makeText(this,"خطا در بازکردن فایل: ${e.message}",Toast.LENGTH_LONG).show();finish()}
 }
 @Suppress("DEPRECATION") private fun hideBars(){window.decorView.systemUiVisibility=View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY or View.SYSTEM_UI_FLAG_FULLSCREEN or View.SYSTEM_UI_FLAG_HIDE_NAVIGATION or View.SYSTEM_UI_FLAG_LAYOUT_STABLE}
 private fun load(u:Uri,e:String):String{val b=contentResolver.openInputStream(u)?.use{it.readBytes()}?:byteArrayOf();val raw=String(b,Charsets.UTF_8).removePrefix("\uFEFF")
  return when(e){
   "epub"->zipHtml(b)
   "docx"->zipEntry(b,"word/document.xml").replace(Regex("</w:p>"),"\n").replace(Regex("<[^>]+>"),"").decodeXml()
   "xlsx"->zipEntry(b,"xl/worksheets/sheet1.xml").replace(Regex("</row>"),"\n").replace(Regex("<c[^>]*>"),"").replace(Regex("</c>")," | ").replace(Regex("<[^>]+>"),"").decodeXml()
   "html","htm"->raw.replace(Regex("(?is)<(script|style).*?</\\1>"),"").replace(Regex("(?i)<br\\s*/?>|</p>|</div>"),"\n").replace(Regex("<[^>]+>"),"").decodeXml()
   "rtf"->raw.replace(Regex("\\'[0-9a-fA-F]{2}")," ").replace(Regex("\\\\[a-zA-Z]+-?\\d* ?"),"").replace(Regex("[{}]"),"")
   "md","markdown"->raw.replace(Regex("(?m)^#{1,6}\\s*"),"").replace(Regex("[*_~]"),"")
   "csv"->raw.replace(",", "   |   ")
   else->raw
  }
 }
 private fun String.decodeXml()=replace("&amp;","&").replace("&lt;","<").replace("&gt;",">").replace("&quot;","\"").replace("&apos;","'")
 private fun zipEntry(b:ByteArray,n:String):String{val z=ZipInputStream(b.inputStream());while(true){val e=z.nextEntry?:break;if(e.name==n)return z.readBytes().toString(Charsets.UTF_8)};return "محتوا پیدا نشد"}
 private fun zipHtml(b:ByteArray):String{val z=ZipInputStream(b.inputStream());val s=StringBuilder();while(true){val e=z.nextEntry?:break;if(e.name.endsWith(".html")||e.name.endsWith(".xhtml"))s.append(z.readBytes().toString(Charsets.UTF_8).replace(Regex("(?i)</p>|</h[1-6]>|<br\\s*/?>"),"\n").replace(Regex("<[^>]+>")," ")).append("\n\n")};return s.toString().decodeXml()}
 override fun onDestroy(){pdf?.close();fd?.close();super.onDestroy()}
}
