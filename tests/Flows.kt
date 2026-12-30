package kg.tabls
class FlowTest{
    @org.junit.Test fun extras(){
        val e=Entry(0,"NVDA","USD",listOf("5","10","20","0.4","1","0.04","0","0"),flow=listOf("2","10","1","2","1","10"))
        val base=listOf("1.2","1.2","2.4","11.2","18.8","7.6","10","20").map{it.decimal()}
        val r=tradeResult(e,base,e.fields.map{it.decimal()})
        check(r[5].compareTo("7.19".decimal())==0)
        check(r[8].compareTo("0.91".decimal())==0)
        check(decode(encode(listOf(e))).single()==e)
        check(runCatching{tradeResult(e,base,e.fields.map{it.decimal()}.dropLast(1)+java.math.BigDecimal.ONE)}.isFailure)
        val csv="Symbol,Quantity,TradePrice,Buy/Sell,IBCommission,TradeDate,CurrencyPrimary\nNVDA,1,10,BUY,-1,20261201,USD\nNVDA,-0.4,15,SELL,-0.5,20261202,USD\nNVDA,-0.6,20,SELL,-1,20261203,USD"
        val rows=brokerCsv(csv)
        check(rows.size==2 && rows.first().fields[6]=="0.4" && rows.last().tariff.sell.last()=="1")
        check(runCatching{brokerCsv(csv.substringBeforeLast("\n"))}.isFailure)
    }
}
