package kg.tabls
import java.math.BigDecimal as D
class TradeUpdate{
    @org.junit.Test fun payout(){
        val e=Entry(0,"NVDA","USD",listOf("0.25","","40","0.4","1","0.04","0.1","0.2"),saleEach=true,sellN="2",saleTaxes=listOf("2","0.3","0.04"))
        val r=tradeResult(e,List(8){if(it==7)D.TEN else D.ZERO},e.fields.map{it.ifBlank{"0"}.decimal()})
        check(r[0].signum()==0 && r[1].compareTo(D("2.21"))==0)
        check(r[8].compareTo(D("1.01"))==0 && r[e.resultIndex].compareTo(D("6.78"))==0)
        check(decode(encode(listOf(e))).single()==e)
    }
    @org.junit.Test fun feeExamples(){
        val row=Entry(0,"NVDA","USD",listOf("500","1000","1000","0.4","1","0.04","0","0"),buyN="5")
        val r=tradeResult(row,List(8){if(it>5)D("1000") else D.ZERO},row.fields.map{it.decimal()})
        check(r[0].compareTo(D("25"))==0 && r[1].compareTo(D("24"))==0)
        for(i in 1..15){
            val e=Entry(i,"","USD",tools[i].initial)
            val v=e.fields.map{it.decimal()}
            check(toolResult(e,v).round(java.math.MathContext(12)).compareTo(tools[i].compute(v).round(java.math.MathContext(12)))==0)
        }
    }
    @org.junit.Test fun catalog(){
        val text="Symbol|Security Name|Market Category|Test Issue|Financial Status|Round Lot Size|ETF|NextShares\nABC|Example - Common Stock|Q|N|N|100|N|N\nXYZ|Example ETF|G|N|N|100|Y|N\nBAD|Test ETF|G|Y|N|100|Y|N\nFile Creation Time: 1230202621:31|||||||"
        val s=parseListing(text,true)
        check(s.date=="2026-12-30" && s.rows=="ABC|0|Example\nXYZ|1|Example ETF\n")
        check(runCatching{parseListing("bad",true)}.isFailure)
    }
}
