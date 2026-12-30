package kg.tabls

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.pdf.PdfDocument
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.platform.LocalContext
import java.io.OutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import kotlinx.coroutines.*

private fun String.xml()=replace("&","&amp;").replace("<","&lt;").replace(">","&gt;")
private fun String.csv()="\""+(if(trimStart().firstOrNull() in listOf('=','+','-','@') && toBigDecimalOrNull()==null)"'" else "")+replace("\"","\"\"")+"\""
private fun excel(data:List<Pair<String,String>>,out:OutputStream){
    val ns="http://schemas.openxmlformats.org"
    val rel="$ns/officeDocument/2006/relationships"
    val sheet="$ns/spreadsheetml/2006/main"
    ZipOutputStream(out).use{z->
        fun part(path:String,s:String){
            z.putNextEntry(ZipEntry(path))
            z.write(("""<?xml version="1.0" encoding="UTF-8"?>"""+s).toByteArray())
            z.closeEntry()
        }
        fun relationships(kind:String,dest:String)="""<Relationships xmlns="$ns/package/2006/relationships"><Relationship Id="rId1" Type="$rel/$kind" Target="$dest"/></Relationships>"""
        part("[Content_Types].xml","""<Types xmlns="$ns/package/2006/content-types"><Default Extension="rels" ContentType="application/vnd.openxmlformats-package.relationships+xml"/><Default Extension="xml" ContentType="application/xml"/><Override PartName="/xl/workbook.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.sheet.main+xml"/><Override PartName="/xl/worksheets/sheet1.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.worksheet+xml"/></Types>""")
        part("_rels/.rels",relationships("officeDocument","xl/workbook.xml"))
        part("xl/_rels/workbook.xml.rels",relationships("worksheet","worksheets/sheet1.xml"))
        part("xl/workbook.xml","""<workbook xmlns="$sheet" xmlns:r="$rel"><sheets><sheet name="Tabls" sheetId="1" r:id="rId1"/></sheets></workbook>""")
        val rows=data.mapIndexed{i,(a,b)->
            val n=i+1
            fun cell(x:String,v:String)="""<c r="$x$n" t="inlineStr"><is><t>${v.xml()}</t></is></c>"""
            val value=if(b.toBigDecimalOrNull()!=null && b.length<=15)"""<c r="B$n"><v>$b</v></c>""" else cell("B",b)
            """<row r="$n">${cell("A",a)}$value</row>"""
        }.joinToString("")
        part("xl/worksheets/sheet1.xml","""<worksheet xmlns="$sheet"><cols><col min="1" max="2" width="45" customWidth="1"/></cols><sheetData>$rows</sheetData></worksheet>""")
    }
}
private fun printPage(c:Canvas, rows:List<Pair<String,String>>,page:Int){
    c.drawColor(0xffffffff.toInt())
    val p=Paint(Paint.ANTI_ALIAS_FLAG)
    p.color=0xff254232.toInt()
    p.textSize=24f
    p.isFakeBoldText=true
    c.drawText("Tabls",36f,52f,p)
    p.textSize=12f
    p.isFakeBoldText=false
    c.drawText("#$page",530f,50f,p)
    rows.forEachIndexed{i,(label,value)->
        val y=96f+i*38f
        p.textAlign=Paint.Align.LEFT
        p.color=0xff56635e.toInt()
        p.textSize=12f
        c.drawText(label,36f,y,p)
        p.textAlign=Paint.Align.RIGHT
        p.color=0xff10221a.toInt()
        p.textSize=14f
        c.drawText(value,559f,y,p)
        p.color=0xffdce3df.toInt()
        c.drawLine(36f,y+10f,559f,y+10f,p)
    }
}
fun generateReport(type:String,rows:List<Pair<String,String>>,out:OutputStream){
    val lines=rows.flatMap{(a,b)-> b.chunked(32).ifEmpty{listOf("")}.mapIndexed{i,x->(if(i==0)a else "") to x}}
    when(type){
        "csv"->out.write(("\uFEFF"+rows.joinToString("\r\n"){it.first.csv()+","+it.second.csv()}).toByteArray())
        "xlsx"->excel(rows,out)
        "pdf"->{val doc=PdfDocument();try{
            lines.chunked(19).forEachIndexed{i,part->
                val page=doc.startPage(PdfDocument.PageInfo.Builder(595,842,i+1).create())
                printPage(page.canvas,part,i+1)
                doc.finishPage(page)
            }
            doc.writeTo(out)} finally {doc.close()}
        }
        "png"->{
            val image=Bitmap.createBitmap(1190,2*(110+lines.size*38),Bitmap.Config.ARGB_8888)
            try{
                val c=Canvas(image)
                c.scale(2f,2f)
                printPage(c,lines,1)
                check(image.compress(Bitmap.CompressFormat.PNG,100,out))
            }finally{image.recycle()}
        }
    }
}
@Composable
fun Reports(rows:List<Pair<String,String>>,tr:(String)->String){
    val context=LocalContext.current
    val scope=rememberCoroutineScope()
    var menu by remember{mutableStateOf(false)}
    var busy by remember{mutableStateOf(false)}
    val formats=mapOf("pdf" to "application/pdf","xlsx" to "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet","csv" to "text/csv","png" to "image/png")
    Box{
        OutlinedButton(enabled=!busy,onClick={menu=true}){Text(tr("Скачать отчёт|Export report|Отчётту жүктөө"))}
        val actions=formats.map{(ext,mime)->
            ext to rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument(mime)){uri->
                if(uri!=null)scope.launch{
                    busy=true
                    val ok=runCatching{
                        withContext(Dispatchers.IO){
                            requireNotNull(context.contentResolver.openOutputStream(uri,"wt")).use{generateReport(ext,rows,it)}
                        }
                    }.isSuccess
                    busy=false
                    Toast.makeText(context,tr(if(ok)"Сохранено|Saved|Сакталды" else "Ошибка записи|Write failed|Жазуу катасы"),Toast.LENGTH_SHORT).show()
                }
            }
        }
        DropdownMenu(expanded=menu,onDismissRequest={menu=false}){
            actions.forEach{(ext,action)->DropdownMenuItem(text={Text(ext.uppercase())},onClick={menu=false;action.launch("Tabls.$ext")})}
        }
    }
}
