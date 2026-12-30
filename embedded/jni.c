#include <jni.h>
#include <stdlib.h>
#include "_cgo_export.h"
JNIEXPORT jstring JNICALL Java_io_github_djordjeveljkovic_agentisland_PrivateNode_connect(JNIEnv *e, jobject obj, jstring dir, jstring host, jstring port, jstring nonce,jstring network) {
    jstring args[]={dir,host,port,nonce,network};
    const char *s[5];
    for(int i=0;i<5;i++) s[i]=(*e)->GetStringUTFChars(e,args[i],NULL);
    char *result=privateConnect((char*)s[0],(char*)s[1],(char*)s[2],(char*)s[3],(char*)s[4]);
    for(int i=0;i<5;i++) (*e)->ReleaseStringUTFChars(e,args[i],s[i]);
    jstring reply=(*e)->NewStringUTF(e,result);
    free(result);
    return reply;
}
JNIEXPORT void JNICALL Java_io_github_djordjeveljkovic_agentisland_PrivateNode_stop(JNIEnv *e, jobject obj) {
    privateStop();
}
