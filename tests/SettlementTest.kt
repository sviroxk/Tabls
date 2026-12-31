package kg.tabls

import java.math.BigDecimal as D
import org.junit.Test

class SettlementTest {
    private fun D.expect(amount:String)=check(compareTo(D(amount))==0){"$this != $amount"}
    private val investor=OrderFee(D("0.4"),D.ONE,D("0.04"),D.ZERO)
    private val example=TargetPrice(D.ONE,D.TEN,D.ZERO,D.ZERO,investor,investor)
    private val position=Entry(0,"ABC","USD",listOf("10","100","160","0.4","1","0.04","0","0"),tariff=Tariff("Investor"))
    private fun settleTrade(e:Entry):List<D>{
        val data=e.fields.map{it.ifBlank{"0"}.decimal()}
        val base=List(8){if(it==6)data[1] else if(it==7)data[2] else D.ZERO}
        return tradeResult(e,base,data)
    }
    @Test fun investorBreakEven(){
        val ui=Entry(4,"","USD",listOf("1","10","0","0")).investorExample()
        ui.targetPrice().minimumPrice(2).expect("12.08")
        example.minimumPrice(2).expect("12.08")
        example.gain(D("12.08")).expect("0")
        example.gain(D("11.08")).expect("-1")
    }
    @Test fun purchaseFeeAlreadyKnown(){
        val e=Entry(4,"","USD",listOf("1","10","1.04","0.4"),flow=listOf("0","0","0","0","1","0.04"))
        toolResult(e,e.fields.map{it.decimal()}).expect("12.08")
    }
    @Test fun goal(){
        val t=example.copy(desiredGain=D("3.50"))
        t.minimumPrice(2).expect("15.58")
        t.gain(t.minimumPrice(2)).expect("3.50")
    }
    @Test fun roundingAndMinimumBoundary(){
        for(size in listOf("0.25","1","3","120"))for(buy in listOf("5","247.91","250","1234.56"))for(digits in 0..6){
            val t=example.copy(units=D(size),purchase=D(buy))
            val result=t.minimumPrice(digits)
            check(t.gain(result)>=D.ZERO)
            check(t.gain(result-D.ONE.movePointLeft(digits))<D.ZERO)
        }
    }
    @Test fun percentageFee(){
        investor.charge(D("1000"),D("500")).expect("24")
        investor.charge(D("250"),D.ONE).expect("1.04")
    }
    @Test fun scenarios(){
        val s=Entry(13,"","USD",tools[13].initial).scenarios()
        s.up.expect("18");s.down.expect("-7");s.sequential.expect("12")
    }
    @Test fun partialSale(){
        val r=settleTrade(position.copy(soldQty="2",fields=position.fields.toMutableList().apply{set(2,"30")}))
        r[0].expect("0.28");r[1].expect("1.08");r[3].expect("20.28");r[5].expect("8.64")
    }
    @Test fun oversell(){check(runCatching{settleTrade(position.copy(soldQty="11"))}.isFailure)}
    @Test fun saleFeeCap(){
        val r=settleTrade(position.copy(tariff=Tariff("Cap","total","1")))
        r[0].expect("1");r[1].expect("1.04")
    }
    @Test fun differentSellSchedule(){
        val r=settleTrade(position.copy(tariff=Tariff("Custom",sell=listOf("1","1","0","0.50"))))
        r[0].expect("1.4");r[1].expect("2.10")
    }
    @Test fun taxOptions(){
        val e=position.copy(flow=listOf("5","10","0","0","2","10"),saleTaxes=listOf("1","0","0"))
        val a=settleTrade(e)
        val b=settleTrade(e.copy(deductWithdrawal=true,deductSaleTax=true))
        a[13].expect("5.72");b[13].expect("5.36")
        (b[5]-a[5]).expect("0.36")
        b[12].expect("0.50");b[14].expect("1.60")
    }
    @Test fun noGainTaxOnLoss(){
        val loss=position.copy(fields=position.fields.toMutableList().apply{set(2,"80")},flow=listOf("","","","","","10"))
        settleTrade(loss)[13].expect("0")
    }
    @Test fun noBasisStillWithholdsDividendTax(){
        val e=position.copy(fields=position.fields.toMutableList().apply{set(1,"")},flow=listOf("5","10","","","","10"))
        val r=settleTrade(e)
        r[12].expect("0.50");r[13].expect("0");r[4].expect("158.60")
    }
    @Test fun localPlans(){
        val file=java.io.File("src/main/assets/tariffs.json")
        val text=file.readText()
        check(verifiedCatalogue(text).getJSONArray("templates").length()>=3)
        check(runCatching{verifiedCatalogue(text.replace("s3-prod.minvest.kg","example.org"))}.isFailure)
    }
    @Test fun passwordBackup(){
        val e=position.copy(deductSaleTax=true,deductWithdrawal=true)
        val clear=backup(listOf(e),"[]")
        val password="тест 123456".toCharArray()
        val file=BackupCrypto.encrypt(clear,password)
        check(BackupCrypto.protected(file) && !file.contains("ABC\""))
        check(decode(BackupCrypto.decrypt(file,password)).single()==e)
        check(runCatching{BackupCrypto.decrypt(file,"неверный".toCharArray())}.isFailure)
        val damaged=file.replaceRange(60,61,if(file[60]=='A')"B" else "A")
        check(runCatching{BackupCrypto.decrypt(damaged,password)}.isFailure)
    }
}
