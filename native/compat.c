// SPDX-License-Identifier: GPL-3.0-or-later
// Adapt the original clients to the app-private Unix socket and JRE layout.
typedef unsigned size_t;
extern int accept4(int,void *,unsigned *,int);
extern void *dlsym(void *, const char *);
extern char *getenv(const char *);
extern size_t strlen(const char *);
extern int strcmp(const char *,const char *);
extern void *memcpy(void *,const void *,size_t);
extern int snprintf(char *,size_t,const char *,...);
#define NEXT ((void *)-1)

int accept(int fd, void *address, unsigned *length) {
    return accept4(fd,address,length,0);
}

int readlink(const char *path,char *buf,size_t len) {
    const char *program=getenv("INK_PROGRAM");
    if (program && !strcmp(path,"/proc/self/exe")) {
        if (len>strlen(program)) len=strlen(program);
        memcpy(buf,program,len);
        return len;
    }
    int (*real)(const char *,char *,size_t)=dlsym(NEXT,"readlink");
    return real(path,buf,len);
}

extern char *strstr(const char *,const char *);
static const char *local(const char *,char *);
void *dlopen(const char *file,int flags) {
    void *(*real)(const char *,int)=dlsym(NEXT,"dlopen");
    if(file && strstr(file,"/libawt_headless.so"))return real("libawt_headless.so",flags);
    if (file && !strcmp(file,"/usr/lib/liblipc.so")) return real("liblipc.so.1.0",flags);
    char b[4096];
    return real(local(file,b),flags);
}

extern int getpgid(int);
int getpgrp(void) { return getpgid(0); }

// Describe the actual app UID for the private D-Bus. No system account database.
extern unsigned getuid(void),getgid(void);
struct User { char *name,*pw; unsigned uid,gid; char *gecos,*home,*shell; };
int getpwuid_r(unsigned uid,struct User *u,char *buf,size_t n,struct User **out) {
    *out=0;
    if (uid!=getuid()) return 0;
    if (n<32) return 34;
    snprintf(buf,n,"ink%u",uid);
    *u=(struct User){buf,"*",uid,getgid(),buf,getenv("HOME"),"/bin/false"};
    *out=u;
    return 0;
}
int getpwnam_r(const char *name,struct User *u,char *buf,size_t n,struct User **out) {
    int rc=getpwuid_r(getuid(),u,buf,n,out);
    if (*out && strcmp(name,u->name)) *out=0;
    return rc;
}
extern char *strdup(const char *), *strcpy(char *,const char *);
char *realpath(const char *path,char *dst) {
    char *(*real)(const char *,char *)=dlsym(NEXT,"realpath");
    char jvm[512];
    snprintf(jvm,sizeof jvm,"%s/lib/server/libjvm.so",getenv("JAVA_HOME"));
    if (!strcmp(path,jvm) || strstr(path,"/usr/java/lib/libawt")) return dst?strcpy(dst,path):strdup(path);
    return real(path,dst);
}
#include "display.c"
