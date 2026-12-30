package kg.tabls
class BackupTest {
@org.junit.Test fun checkBackup(){
    val plan="""[{"name":"My fee","rate":"0.4","minimum":"1","unit":"0.04","flat":"0","currency":"USD"}]"""
    val restored=mergedPlans(backup(emptyList(),plan),"[]")
    check(org.json.JSONArray(restored).getJSONObject(0).getString("name")=="My fee")
    check(org.json.JSONArray(mergedPlans(backup(emptyList(),plan),restored)).length()==1)
    val entries=tools.mapIndexed {n,t->Entry(n,"NVDA","USD", if(n==0)t.initial+listOf("0.4","1","0.04","0","0") else t.initial, star=n==0)}
    check(decode(encode(entries))==entries)
    check(runCatching{ decode("{\"records\":[{}]}") }.isFailure)
    check(runCatching{ decode(encode(entries).replace("USD","USD/ABC")) }.isFailure)
    println("Backup round-trip OK")
}
}
