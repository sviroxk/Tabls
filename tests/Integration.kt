package kg.tabls

import java.math.BigDecimal as D
import java.io.File
class IntegrationTest {
@org.junit.Test fun checkIntegration(){
    val row=Entry(0,"NVDA","USD",listOf("5","10","20","0.4","1","0.04","0","0"))
    val base=listOf("1.2","1.2","2.4","11.2","18.8","7.6","10","20").map{D(it)}
    fun profit(e:Entry)=tradeResult(e,base,e.fields.map{it.decimal()})[5]
    check(profit(row).compareTo(D("7.6"))==0)
    check(profit(row.copy(buyParts="4",sellParts="7;8")).compareTo(D("4.6"))==0)
    check(profit(row.copy(soldQty="2")).compareTo(D("14.44"))==0)
    val ibkr=row.copy(tariff=Tariff("IBKR","total","1"),fields=listOf("5","10","20","0","1","0.005","0","0"))
    check(profit(ibkr).compareTo(D("9.7"))==0)
    val csv="symbol,quantity,buy,sell,currency,fees,tax,date\nNVDA,5,10,20,USD,2.40,0,2026-12-30"
    check(brokerCsv(csv).single().fields[6].decimal().compareTo(D("1.2"))==0)
    check(runCatching{brokerCsv("no;data")}.isFailure)
    val rows=listOf("Покупка" to "10","Продажа" to "20","Результат" to "7.6","Тикер" to "=test")
    val out=java.io.ByteArrayOutputStream()
    generateReport("xlsx",rows,out)
    val worksheet=java.util.zip.ZipInputStream(out.toByteArray().inputStream()).use { zip ->
        var xml=""
        while(true){
            val part=zip.nextEntry?:break
            if(part.name=="xl/worksheets/sheet1.xml")xml=zip.readBytes().decodeToString()
        }
        xml
    }
    check("=test" in worksheet && "<f>" !in worksheet && "<v>7.6</v>" in worksheet)
    out.reset()
    generateReport("csv",rows,out)
    check("'=test" in out.toString("UTF-8"))
}
}
