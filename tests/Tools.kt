package kg.tabls
class ToolsTest {
@org.junit.Test fun checkTools(){
 val r=adjustOrders(listOf("1.2","1.2","2.4","11.2","18.8","7.6","10","20").map{it.toBigDecimal()},listOf("5","10","20","0.4","1","0.04","0","0").map{it.toBigDecimal()},"4","7;8")
 check(r[5].compareTo("4.6".toBigDecimal())==0)
 check(runCatching{orderValues(10.toBigDecimal(),"4;6")}.isFailure)
 val expected=listOf("10","1.2","180","8","2.48","4","1253.65","1246.18","874.50","3.50","9","100","17","12","5","8.42")
 check(tools.size==16)
 tools.forEachIndexed {i,t->
 check(t.initial.size==t.fields.size)
 val v=t.compute(t.initial.map { it.decimal() }).setScale(2,java.math.RoundingMode.HALF_UP)
 println("$i $v")
 check(v.compareTo(expected[i].toBigDecimal())==0)
 }
}
}
