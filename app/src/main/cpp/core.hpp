#pragma once
#include <algorithm>
#include <array>
#include <stdexcept>
#include <string>

namespace tabls {
// Nonnegative decimal coefficients, signed differences only at output.
// No binary floating point and no intermediate rounding.
class Decimal {
    std::string digits;
    size_t scale;
    Decimal(std::string d, size_t s) : digits(d), scale(s) {
        auto first = digits.find_first_not_of('0');
        digits = first == std::string::npos ? "0" : digits.substr(first);
    }
    std::string aligned(size_t s) const {
        auto a = digits + std::string(s-scale, '0');
        if (a.size()>256) throw std::overflow_error("coefficient");
        return std::string(2 + 256 - a.size(), '0') + a;
    }
public:
    explicit Decimal(std::string s, bool derived=false) : scale(0) {
        const size_t bound=derived?60:30;
        auto pos = s.find('.');
        if (pos != std::string::npos) {
            scale = s.size()-pos-1;
            s.erase(pos,1);
        }
        if (s.empty() || scale>bound || s.size()-scale>bound ||
            s.find_first_not_of("0123456789")!=std::string::npos)
            throw std::invalid_argument("decimal");
        *this = Decimal(s,scale);
    }
    std::string str() const {
        auto a=digits;
        if (scale) {
            if (a.size()<=scale) a.insert(0,scale+1-a.size(),'0');
            a.insert(a.size()-scale,".");
            while (a.back()=='0') a.pop_back();
            if (a.back()=='.') a.pop_back();
        }
        return a;
    }
    Decimal operator*(const Decimal& b) const {
        std::string r(digits.size()+b.digits.size(),'0');
        for(int i=int(digits.size())-1;i>=0;--i) {
            int carry=0;
            for(int j=int(b.digits.size())-1;j>=0;--j) {
                int x=(digits[i]-'0')*(b.digits[j]-'0')+r[i+j+1]-'0'+carry;
                r[i+j+1]=char('0'+x%10);
                carry=x/10;
            }
            r[i]=char('0'+carry);
        }
        return Decimal(r,scale+b.scale);
    }
    bool operator<(const Decimal& b) const {
        auto s=std::max(scale,b.scale);
        return aligned(s)<b.aligned(s);
    }
    Decimal combine(const Decimal& b,int sign) const {
        auto s=std::max(scale,b.scale);
        auto a=aligned(s), y=b.aligned(s);
        int carry=0;
        for(int i=int(a.size())-1;i>=0;--i) {
            int x=a[i]-'0'+sign*(y[i]-'0')+carry;
            a[i]=char('0'+(x+10)%10);
            carry=x<0?-1:x/10;
        }
        if(carry) throw std::overflow_error("range");
        return Decimal(a,s);
    }
    Decimal operator+(const Decimal& b) const { return combine(b,1); }
    std::string minus(const Decimal& b) const {
        return *this<b ? "-"+b.combine(*this,-1).str() : combine(b,-1).str();
    }
};
using Fields=std::array<std::string,8>;
inline Fields calculate(const Fields& f) {
    Decimal qty(f[0]), buy(f[1],true), sale(f[2],true), rate(f[3]), minimum(f[4]),
            unit(f[5]), fixed(f[6]), tax(f[7]);
    if(qty.str()=="0" || buy.str()=="0") throw std::invalid_argument("zero");
    auto fee=[&](Decimal total){
        return std::max(minimum,total*rate*Decimal("0.01"))+unit*qty+fixed;
    };
    auto a=fee(buy), b=fee(sale), spent=buy+a, costs=b+tax;
    return {a.str(),b.str(),(a+b).str(),spent.str(),sale.minus(costs),
            sale.minus(spent+costs),buy.str(),sale.str()};
}
}
