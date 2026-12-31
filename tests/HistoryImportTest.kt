package kg.tabls

import org.junit.Test

class HistoryImportTest {
    private val header="Symbol,Quantity,TradePrice,Buy/Sell,IBCommission,TradeDate,CurrencyPrimary"
    private val buy="ABC,2,10,BUY,1,20261201,USD"
    private val sell="ABC,-1,15,SELL,0.1,20261201,USD"
    private val target=Entry(4,"","USD",listOf("1","10","0","0")).investorExample()
    @Test fun equalOrders(){
        val e=target.copy(buyN="2",sellN="3")
        check(e.targetPrice().minimumPrice(2).toPlainString()=="15.08")
        check(e.copy(type=5,fields=e.fields+"5").targetPrice().minimumPrice(2).toPlainString()=="20.08")
    }
    @Test fun alreadyPaid(){
        val e=target.copy(buyFeeIncluded=true,fields=listOf("1","10","1.04","0.4"))
        check(e.targetPrice().minimumPrice(2).toPlainString()=="12.08")
    }
    @Test fun partial(){
        val p=previewCsv("$header\n$sell\n$buy")
        check(p.openLots==1 && p.estimatedOrder)
        val e=p.closed.single()
        check(e.buyCredit=="0.5" && e.sellCredit=="0.1")
        check(decode(encode(p.closed))==p.closed)
        check(previewCsv("$header\n$buy").closed.isEmpty())
    }
    @Test fun byTime(){
        val h="$header,TradeTime\n$sell,110000\n$buy,"
        check(!previewCsv(h+"100000").estimatedOrder)
        check((runCatching{previewCsv(h+"120000")}.exceptionOrNull() as CsvIssue).line==2)
    }
    @Test fun issues(){
        for(csv in listOf("$header\n\n$buy\nABC,x,15,SELL,-1,20261201,USD",
            "$header,ClientAccountID\n\n$buy,A\n$sell,B","$header\n\n$buy\n"+sell.replace("USD","EUR"))){
            check((runCatching{previewCsv(csv)}.exceptionOrNull() as CsvIssue).line==4)
        }
    }
    @Test fun history(){
        val rows=List(505){target.copy(time=it.toLong(),star=it==0)}
        check(decode(encode(rows))==rows)
    }
}
