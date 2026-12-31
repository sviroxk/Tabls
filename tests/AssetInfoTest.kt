package kg.tabls

class AssetInfoTest {
    @org.junit.Test fun localizedHelp(){
        for(i in 0..6)check(assetGuide(i).split('|').count{it.isNotBlank()}==3)
        for(item in instruments.filter{it.category in 0..1})
            check(item.description().split('|').count{it.isNotBlank()}==3){item.name}
    }
}

class QuoteLabelsTest {
    @org.junit.Test fun totals(){
        val trade=Entry(0,"NVDA","USD",listOf("3","10","20","0","0","0","0","0"))
        check(trade.quoteInput("134.28")=="402.84")
        check(trade.copy(saleEach=true).quoteInput("134.28")=="134.28")
        check(trade.copy(soldQty="0.25").quoteInput("134.28")=="33.57")
        check(trade.copy(type=8).quoteInput("87.5")=="87.5")
        check(quoteTitle(0,false,"NVDA").startsWith("Цена 1 акции NVDA"))
    }
}
