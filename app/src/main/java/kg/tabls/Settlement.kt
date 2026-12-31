package kg.tabls

import java.math.BigDecimal as Money
import java.math.RoundingMode.CEILING

// Stable numeric IDs belong to the JSON schema, not the order of this enum.
enum class CalculatorKind(val id:Int) {
    SALE(0), FEE(1), DIVIDENDS(2), AVERAGE(3), BREAK_EVEN(4), TARGET(5),
    COMPOUND(6), REINVEST(7), FX(8), BROKERS(9), BUYING_POWER(10),
    INFLATION(11), RISK(12), SCENARIOS(13), TAX(14), BOND(15)
}
val Entry.kind get()=CalculatorKind.entries.first{it.id==type}
val Entry.isTarget get()=kind==CalculatorKind.BREAK_EVEN || kind==CalculatorKind.TARGET
private val zero=Money.ZERO
private val one=Money.ONE
private fun Money.rateFraction():Money{
    require(this in zero..Money("100"))
    return movePointLeft(2)
}

data class OrderFee(
    val percent:Money,
    val minimum:Money,
    val perShare:Money,
    val flat:Money
){
    fun charge(value:Money,units:Money,includeUnitsInMinimum:Boolean=false):Money{
        val variable=value*percent.movePointLeft(2)
        val unitFee=units*perShare
        return flat+if(includeUnitsInMinimum) maxOf(minimum,variable+unitFee)
                    else maxOf(minimum,variable)+unitFee
    }
}

data class TargetPrice(
    val units:Money,
    val purchase:Money,
    val otherCosts:Money,
    val desiredGain:Money,
    val buy:OrderFee,
    val sell:OrderFee,
    val purchaseOrders:Int=1,
    val saleOrders:Int=1
){
    init {require(purchaseOrders in 1..999 && saleOrders in 1..999)}
    private val buyTotal=buy.copy(minimum=buy.minimum*purchaseOrders.toBigDecimal(),
        flat=buy.flat*purchaseOrders.toBigDecimal())
    private val saleTotal=sell.copy(minimum=sell.minimum*saleOrders.toBigDecimal(),
        flat=sell.flat*saleOrders.toBigDecimal())
    val purchaseFee get()=buyTotal.charge(purchase,units)
    fun saleFee(price:Money)=saleTotal.charge(price*units,units)
    private val cost get()=purchase+otherCosts+purchaseFee
    fun gain(price:Money):Money{
        val total=price*units
        return total-saleFee(price)-cost
    }
    fun minimumPrice(digits:Int):Money{
        require(units>zero && sell.percent<Money("100") && digits in 0..90)
        val needed=cost+desiredGain+saleTotal.flat+units*sell.perShare
        val underMinimum=(needed+saleTotal.minimum).divide(units,digits,CEILING)
        val overMinimum=needed.divide(units*(one-sell.percent.rateFraction()),digits,CEILING)
        return maxOf(underMinimum,overMinimum).also{check(gain(it)>=desiredGain)}
    }
}

fun Entry.targetPrice():TargetPrice{
    require(isTarget)
    val (units,purchase,otherCosts,sellRate)=fields.map{it.decimal()}
    val fees=flow.map{it.ifBlank{"0"}.decimal()}
    val (flat,sharedUnit,buyRate,buyMinimum,sellMinimum)=fees
    val saleUnit=if(flow.last().isBlank())sharedUnit else fees.last()
    return TargetPrice(units,purchase,otherCosts,fields.getOrNull(4)?.decimal()?:zero,
        if(buyFeeIncluded)OrderFee(zero,zero,zero,zero) else OrderFee(buyRate,buyMinimum,sharedUnit,flat),
        OrderFee(sellRate,sellMinimum,saleUnit,flat),orderCount(false),orderCount(true))
}

data class ScenarioResults(val up:Money,val down:Money,val sequential:Money)
fun Entry.scenarios():ScenarioResults{
    require(kind==CalculatorKind.SCENARIOS)
    val (investment,rise,fall,costs)=fields.map{it.decimal()}
    val (extra,buyRate,sellRate)=flow.map{it.ifBlank{"0"}.decimal()}
    fun net(multiplier:Money):Money{
        val sale=investment*multiplier
        return sale*(one-sellRate.rateFraction())-investment*(one+buyRate.rateFraction())-costs-extra
    }
    val rising=one+rise.movePointLeft(2)
    val falling=one-fall.rateFraction()
    return ScenarioResults(net(rising),net(falling),net(rising*falling))
}

// The JNI and backup formats stay compatible with the first release.
data class BrokerTotals(
    val buyFee:Money,val sellFee:Money,val fees:Money,val spent:Money,
    val proceeds:Money,val profit:Money,val purchase:Money,val sale:Money
){
    companion object{
        fun from(raw:List<Money>)=BrokerTotals(raw[0],raw[1],raw[2],raw[3],raw[4],raw[5],raw[6],raw[7])
    }
}
data class CashFlows(
    val dividends:Money,val dividendPercent:Money,val conversionBuy:Money,
    val conversionSell:Money,val withdrawal:Money,val gainPercent:Money
){
    companion object{
        fun from(entry:Entry):CashFlows{
            val values=entry.flow.map{it.ifBlank{"0"}.decimal()}
            return CashFlows(values[0],values[1],values[2],values[3],values[4],values[5])
        }
    }
}

fun settle(e:Entry,broker:BrokerTotals,fixedTax:Money):List<Money>{
    val cash=CashFlows.from(e)
    val quantity=e.soldQty.ifEmpty{e.fields.first()}.decimal()
    val (salePercent,perOrder,perShare)=e.saleTaxes.map{it.ifBlank{"0"}.decimal()}
    val saleTax=broker.sale*salePercent.rateFraction()+
        perOrder*e.orderCount(true).toBigDecimal()+perShare*quantity
    val buyFx=broker.purchase*cash.conversionBuy.rateFraction()
    val sellFx=broker.sale*cash.conversionSell.rateFraction()
    val cost=broker.spent+buyFx
    require(e.saleOnly || cost>zero)
    require(e.saleOnly || cash.gainPercent.signum()==0 || fixedTax.signum()==0)
    var taxable=broker.profit-buyFx-sellFx
    if(e.deductWithdrawal)taxable-=cash.withdrawal
    if(e.deductSaleTax)taxable-=saleTax
    val gainTax=if(e.saleOnly)zero else maxOf(zero,taxable)*cash.gainPercent.rateFraction()
    val dividendTax=cash.dividends*cash.dividendPercent.rateFraction()
    val payout=broker.proceeds-sellFx-cash.withdrawal-gainTax-saleTax
    val allFees=broker.fees+buyFx+sellFx+cash.withdrawal
    val profit=payout-cost+cash.dividends-dividendTax
    return listOf(broker.buyFee,broker.sellFee,allFees,cost,payout,profit,broker.purchase,
        broker.sale,fixedTax+gainTax+dividendTax+saleTax,cash.dividends,buyFx,sellFx,dividendTax,
        gainTax,saleTax)
}

fun Entry.investorExample():Entry{
    require(isTarget)
    val inputs=fields.toMutableList()
    inputs[2]="0"
    inputs[3]="0.4"
    return copy(buyFeeIncluded=false,fields=inputs,flow=listOf("0","0.04","0.4","1","1","0.04"))
}
