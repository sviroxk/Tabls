package kg.tabls

fun main(){
    for(provider in listOf("НБКР","Frankfurter","Coinbase")){
        val crypto=provider=="Coinbase"
        val q=marketQuote(provider,if(crypto)"BTC" else "USD",if(crypto)"USD" else "KGS")
        check(q.price.decimal().signum()>0 && q.stamp.isNotBlank())
        println("$provider OK, candles: "+q.bars.size)
    }
}
