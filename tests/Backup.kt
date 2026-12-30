package kg.tabls
fun main(){
    val entries=tools.mapIndexed {n,t->Entry(n,"NVDA","USD", if(n==0)t.initial+listOf("0.4","1","0.04","0","0") else t.initial, star=n==0)}
    check(decode(encode(entries))==entries)
    check(runCatching{ decode("{\"records\":[{}]}") }.isFailure)
    check(runCatching{ decode(encode(entries).replace("USD","USD/ABC")) }.isFailure)
    println("Backup round-trip OK")
}
