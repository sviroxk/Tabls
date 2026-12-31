package kg.tabls

import java.math.BigDecimal
import java.math.RoundingMode.HALF_UP

fun compactAmount(raw:String):String=runCatching{
    val value=raw.decimal()
    val scale=maxOf(8,value.scale()-value.precision()+6)
    if(value.scale()<=scale)raw
    else value.setScale(scale,HALF_UP).stripTrailingZeros().toPlainString().replace('.',if(',' in raw)',' else '.')
}.getOrDefault(raw)

private fun Entry.unitsAt(i:Int)=if(i==2 && soldQty.isNotEmpty())soldQty.decimal() else fields[0].decimal()

fun Entry.gross(i:Int):BigDecimal{
    val units=unitsAt(i)
    val price=fields[i].decimal()
    val saved=if(i==1)buyTotal else sellTotal
    // Only use a saved total while its unit price and quantity still match.
    if(saved.isNotEmpty() && units.signum()>0){
        val total=saved.decimal()
        if(total.divide(units,30,HALF_UP).compareTo(price)==0)return total
    }
    return units*price
}

fun Entry.changePriceMode(i:Int,unit:Boolean):Entry{
    require(type==0 && i in 1..2)
    val data=fields.toMutableList()
    val saved=if(unit)data[i] else ""
    if(data[i].isNotBlank()){
        val quantity=unitsAt(i)
        require(quantity.signum()>0)
        val amount=data[i].decimal()
        val value=if(unit)amount.divide(quantity,30,HALF_UP) else gross(i)
        require(value.signum()!=0 || amount.signum()==0)
        data[i]=value.stripTrailingZeros().toPlainString().also{it.decimal()}
    }
    return if(i==1)copy(each=unit,fields=data,buyTotal=saved)
        else copy(saleEach=unit,fields=data,sellTotal=saved)
}

fun quoteTitle(asset:Int,fx:Boolean,code:String):String=when{
    fx->"Курс за 1 $code|Rate per 1 $code|1 $code курсу"
    asset==0->"Цена 1 акции $code|Price per share of $code|1 $code акциясынын баасы"
    asset==1->"Цена 1 пая ETF $code|Price per ETF share · $code|1 ETF үлүшү · $code"
    asset==3->"Цена 1 монеты $code|Price per coin · $code|1 $code монетасынын баасы"
    else->"Цена за 1 ед. $code|Price per unit · $code|1 даананын баасы · $code"
}

fun Entry.quoteInput(price:String):String{
    if(type==8 || saleEach)return price
    val qty=soldQty.ifEmpty{fields[0]}.decimal()
    require(qty.signum()>0)
    return (price.decimal()*qty).stripTrailingZeros().toPlainString().also{it.decimal()}
}
