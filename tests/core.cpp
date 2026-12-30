#include "../app/src/main/cpp/core.hpp"
#include <cassert>
int main(){
    using namespace tabls;
    Fields f={"5","10","20","0.4","1","0.04","0","0"};
    auto r=calculate(f);
    assert(r[2]=="2.4" && r[4]=="18.8" && r[5]=="7.6");
    f[2]="12.4"; assert(calculate(f)[5]=="0");
    f[2]="0"; assert(calculate(f)[5]=="-12.4");
    f[0]="500"; f[2]="1000"; assert(calculate(f)[1]=="24");
    f[0]="0.5"; assert(calculate(f)[1]=="4.02");
    f[0]="0.000000000000000000000000000001";
    assert(calculate(f)[1]=="4.00000000000000000000000000000004");
    Fields tiny={"1","0."+std::string(59,'0')+"1","1","0","0","0","0","0"};
    assert(calculate(tiny)[5]=="0."+std::string(60,'9'));
    for(auto s:{"-1","1e4","1.2.3","","0","0.0000000000000000000000000000001"}){
        f[0]=s;
        try{ calculate(f); assert(false); }catch(const std::invalid_argument&){}
    }
}
