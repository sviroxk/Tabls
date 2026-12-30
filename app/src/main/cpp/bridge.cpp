#include <jni.h>
#include "core.hpp"
extern "C" JNIEXPORT jstring JNICALL
Java_kg_tabls_MainActivity_compute(JNIEnv* env, jobject, jobjectArray input) {
    tabls::Fields f;
    if (!input || env->GetArrayLength(input)!=8) return nullptr;
    try {
        for(int i=0;i<8;i++){
            auto item=static_cast<jstring>(env->GetObjectArrayElement(input,i));
            if(!item) return nullptr;
            auto p=env->GetStringUTFChars(item,nullptr);
            if(!p) return nullptr;
            f[i]=p;
            env->ReleaseStringUTFChars(item,p);
            env->DeleteLocalRef(item);
        }
        std::string result;
        for(auto& value:tabls::calculate(f)) result+=value+";";
        return env->NewStringUTF(result.c_str());
    } catch(const std::exception&) { return nullptr; }
}
