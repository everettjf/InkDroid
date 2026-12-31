// SPDX-License-Identifier: GPL-3.0-or-later
// Loaded only in the app's private glibc session.
extern int strncmp(const char *,const char *,unsigned);
extern char *strstr(const char *,const char *);
extern int execv(const char *,char *const *);
extern int *__errno_location(void);
static const char *local(const char *p,char *b) {
    if(!p || *p!='/' || !getenv("INK_SESSION")) return p;
    if(!strcmp(p,"/dev/mmcblk0p9"))p="/tmp/varlocal-size";
    if(!strcmp(p,"/dev/fb0"))p="/tmp/fb0";
    if(!strcmp(p,"/var/lib/xkb/server-9.xkm"))p="/tmp/server-9.xkm";
    if(!strcmp(p,"/proc/usid") || !strcmp(p,"/proc/board_id") || !strcmp(p,"/proc/device_type_id") || !strcmp(p,"/proc/product_name")){
        snprintf(b,4096,"%s%s",getenv("HOME"),p);return b;
    }
    if(!strncmp(p,"/var/local/cc.db",16) || !strncmp(p,"/var/local/dcm.db",17)){
        snprintf(b,4096,"%s/offline/%s",getenv("HOME"),p+11);return b;
    }
    const char *prefixes[]={"/tmp","/var","/usr","/app","/opt","/mnt","/etc","/lib","/run",0};
    for(int i=0;prefixes[i];i++){
        unsigned n=strlen(prefixes[i]);
        if(!strncmp(p,prefixes[i],n) && (!p[n] || p[n]=='/')){
            if(snprintf(b,4096,"%s%s",getenv("HOME"),p)>=4096) return "/dev/null/overflow";
            return b;
        }
    }
    return p;
}
#define MAP1(ret,fun) ret fun(const char *p){char b[4096];ret (*f)(const char*)=dlsym(NEXT,#fun);return f(local(p,b));}
#define MAP2(ret,fun,t) ret fun(const char *p,t v){char b[4096];ret (*f)(const char*,t)=dlsym(NEXT,#fun);return f(local(p,b),v);}
MAP1(int,unlink)
MAP1(int,chdir)
MAP1(void*,opendir)
MAP2(int,mkdir,unsigned)
MAP2(int,access,int)
MAP2(int,stat,void*)
MAP2(int,stat64,void*)
MAP2(int,lstat,void*)
MAP2(int,lstat64,void*)
MAP2(void*,fopen,const char*)
MAP2(void*,fopen64,const char*)
static int panel_fd=-1,storage_fd=-1;
#define OPEN(fun) int fun(const char *p,int flags,...){char b[4096];unsigned mode=0; if(flags&0100){__builtin_va_list a;__builtin_va_start(a,flags);mode=__builtin_va_arg(a,unsigned);__builtin_va_end(a);}int (*f)(const char*,int,...)=dlsym(NEXT,#fun);int fd=f(local(p,b),flags,mode); if(!strcmp(p,"/dev/fb0"))panel_fd=fd; if(!strcmp(p,"/dev/mmcblk0p9"))storage_fd=fd; return fd;}
OPEN(open)
OPEN(open64)
struct unixaddr { unsigned short family; char path[108]; };
static int xsocket(const char *name,int fd,const struct unixaddr *a,unsigned len){
    int (*real)(int,const void*,unsigned)=dlsym(NEXT,name);
    if(!a || a->family!=1 || len<3 || len>sizeof(*a) || !getenv("INK_SESSION")) return real(fd,a,len);
    struct unixaddr addr={1,{0}};
    char path[109]={0};
    memcpy(path,a->path,len-2);
    int abstract=!path[0];
    if(!strncmp(path+abstract,"/tmp/.X11-unix/X",16)){
        if(abstract){*__errno_location()=111;return -1;}
        int n=snprintf(addr.path,108,"%s%s",getenv("HOME"),path);
        if(n>=108) { *__errno_location()=36;return -1; }
        return real(fd,&addr,3+n);
    }
    return real(fd,a,len);
}
int bind(int fd,const struct unixaddr *a,unsigned len){return xsocket("bind",fd,a,len);}
int connect(int fd,const struct unixaddr *a,unsigned len){return xsocket("connect",fd,a,len);}
// Xvfb invokes xkbcomp via a shell. Only launch our packaged compiler with
// fixed options, inheriting its keymap through stdin.
extern int dprintf(int,const char*,...);
int execl(const char *path,const char *arg,...){
    __builtin_va_list ap;__builtin_va_start(ap,arg);
    const char *opt=__builtin_va_arg(ap,const char*);
    const char *cmd=opt && !strcmp(opt,"-c")?__builtin_va_arg(ap,const char*):0;
    __builtin_va_end(ap);
    if(cmd && !strcmp(path,"/bin/sh") && getenv("INK_SESSION") && strstr(cmd,"xkbcomp")){
        char output[512];
        snprintf(output,sizeof output,"%s/tmp/server-9.xkm",getenv("HOME"));
        dprintf(2,"keymap: %s\n",cmd);
        char *argv[]={getenv("INK_HOST"),getenv("INK_LD"),"--library-path",getenv("INK_LIBS"),
          "usr/bin/xkbcomp","-w","0","-Rusr/share/X11/xkb","-xkm","-",output,0};
        return execv(argv[0],argv);
    }
    *__errno_location()=38;return -1;
}
extern int dprintf(int,const char*,...);
int sigaction(int sig,const void *act,void *old){
    int (*f)(int,const void*,void*)=dlsym(NEXT,"sigaction");
    if(sig==31 && getenv("INK_SESSION")) act=0;
    return f(sig,act,old);
}
#define XSTAT(fun) int fun(int v,const char *p,void *s){char b[4096];int (*f)(int,const char*,void*)=dlsym(NEXT,#fun);return f(v,local(p,b),s);}
XSTAT(__xstat)
XSTAT(__xstat64)
XSTAT(__lxstat)
XSTAT(__lxstat64)
extern int renameat2(int,const char*,int,const char*,unsigned);
int link(const char *p,const char *q){
    char b[4096],c[4096];
    if(getenv("INK_SESSION") && !strcmp(q,"/tmp/.X9-lock"))
        return renameat2(-100,local(p,b),-100,local(q,c),1);
    // Fontconfig only needs an exclusive lock in our private cache.
    // Use the same atomic no-replace operation as Xvfb's lock file.
    const char *home=getenv("HOME");
    if(home && getenv("INK_SESSION") && !strncmp(p,home,strlen(home)) &&
       !strncmp(q,home,strlen(home)) && strstr(p,"/tmp/") && strstr(q,"/tmp/") &&
       strstr(p,".cache-3.TMP-") && strstr(q,".cache-3.LCK"))
        return renameat2(-100,p,-100,q,1);
    int (*f)(const char*,const char*)=dlsym(NEXT,"link");
    return f(local(p,b),local(q,c));
}
int backtrace(void **array,int n){
    if(getenv("INK_PROGRAM") && strstr(getenv("INK_PROGRAM"),"Xvfb"))return 0;
    int (*f)(void**,int)=dlsym(NEXT,"backtrace");
    return f(array,n);
}
// Xkbcomp is already running as the app UID and GID.
int setuid(unsigned id){
    if(id==getuid())return 0;
#ifdef INK_DBT
    *__errno_location()=1;return -1;
#endif
    int (*f)(unsigned)=dlsym(NEXT,"setuid");return f(id);
}
int setgid(unsigned id){
    if(id==getgid())return 0;
#ifdef INK_DBT
    *__errno_location()=1;return -1;
#endif
    int (*f)(unsigned)=dlsym(NEXT,"setgid");return f(id);
}
// Route firmware log messages to the per-process private log.
extern int vdprintf(int,const char*,__builtin_va_list);
void syslog(int priority,const char *format,...){
    if(!getenv("INK_SESSION"))return;
    __builtin_va_list ap;__builtin_va_start(ap,format);
    vdprintf(2,format,ap);__builtin_va_end(ap);
    dprintf(2,"\n");
}
void vsyslog(int priority,const char *format,__builtin_va_list ap){
    if(getenv("INK_SESSION")){vdprintf(2,format,ap);dprintf(2,"\n");}
}
// ARM glibc uses the historical socket entry points absent from Android.
extern int recvfrom(int,void*,unsigned,int,void*,unsigned*);
extern int sendto(int,const void*,unsigned,int,const void*,unsigned);
int recv(int fd,void *p,unsigned n,int flags){return recvfrom(fd,p,n,flags,0,0);}
int send(int fd,const void *p,unsigned n,int flags){return sendto(fd,p,n,flags,0,0);}
// App-private shared files implement the device capability table on Android.
extern int close(int),ftruncate64(int,long long),lseek(int,int,int);
extern void *mmap(void*,unsigned,int,int,int,int);
extern int munmap(void*,unsigned);
static struct {void *address;unsigned length;} segments[16];
int shmget(int key,unsigned size,int flags){
    char path[96];snprintf(path,sizeof path,"tmp/shm-%08x",key);
    int fd=open(path,2|((flags&01000)?0100:0),0600);
    if(fd<0)return -1;
    int n=lseek(fd,0,2);
    if(size>16*1024*1024 || (n==0 && size && ftruncate64(fd,size)<0) || (n>0 && size>(unsigned)n)){
        close(fd);*__errno_location()=22;return -1;
    }
    return fd;
}
void *shmat(int fd,const void *hint,int flags){
    int size=lseek(fd,0,2);
    if(size<=0 || size>16*1024*1024)return (void*)-1;
    for(int i=0;i<16;i++)if(!segments[i].address){
        void *a=mmap(0,size,(flags&010000)?1:3,1,fd,0);
        close(fd);
        if(a!=(void*)-1){segments[i].length=size;segments[i].address=a;}
        return a;
    }
    *__errno_location()=12;return (void*)-1;
}
int shmdt(const void *a){
    for(int i=0;i<16;i++)if(a && segments[i].address==a){
        segments[i].address=0;return munmap((void*)a,segments[i].length);
    }
    *__errno_location()=22;return -1;
}
MAP1(int,remove)
// Linux fb_var_screeninfo, queried by devcap for panel metrics.
extern void *memset(void*,int,unsigned);
int ioctl(int fd,unsigned long request,void *arg){
    const char *exe=getenv("INK_PROGRAM");
    if(exe && strstr(exe,"/devcap-daemon") && fd>=0 && arg){
        if(fd==storage_fd && (request==0x80041272 || request==0x1260 || request==0x80081272)){
            if(request==0x1260)*(unsigned*)arg=1048576;
            else *(unsigned long long*)arg=536870912;
            return 0;
        }
        if(fd==panel_fd && request==0x4600){
            unsigned *v=memset(arg,0,160);
            v[0]=v[2]=1080;v[1]=v[3]=1440;v[6]=8;v[7]=1;
            v[22]=122;v[23]=91;
            return 0;
        }
        dprintf(2,"Unhandled device query %x\n",request);
    }
    int (*f)(int,unsigned long,void*)=dlsym(NEXT,"ioctl");return f(fd,request,arg);
}
void __syslog_chk(int priority,int flag,const char *format,...){
    __builtin_va_list ap;__builtin_va_start(ap,format);
    vsyslog(priority,format,ap);__builtin_va_end(ap);
}
// Local-only IPCN service names. Cross-process calls use LIPC in this preview.
// No Kindle registration or discovery calls go to Android's ServiceManager.
struct service { char name[240]; void *endpoint; };
static struct service endpoints[128];
static unsigned endpoint_count;
int ipcn_service_register(void *rt,const char *name,void *endpoint){
    if(!name || !endpoint || strlen(name)>=sizeof endpoints[0].name)return -1;
    unsigned i=__atomic_fetch_add(&endpoint_count,1,__ATOMIC_RELAXED);
    if(i>=128)return -1;
    strcpy(endpoints[i].name,name);
    __atomic_store_n(&endpoints[i].endpoint,endpoint,__ATOMIC_RELEASE);
    dprintf(2,"Local IPCN service: %s\n",name);
    return 0;
}
int ipcn_service_unregister(void *rt,const char *name){
    if(!name)return -1;
    for(unsigned i=0;i<128;i++){
        if(__atomic_load_n(&endpoints[i].endpoint,__ATOMIC_ACQUIRE) && !strcmp(endpoints[i].name,name)){
            __atomic_store_n(&endpoints[i].endpoint,0,__ATOMIC_RELEASE);return 0;
        }
    }
    return -1;
}
int ipcn_service_bind(void *rt,const char *name,void *cb){return -1;}
int ipcn_service_unbind(void *rt,const char *name,void *cb){return -1;}
char *bindtextdomain(const char *domain,const char *dir){
    char b[4096];
    char *(*real)(const char*,const char*)=dlsym(NEXT,"bindtextdomain");
    return real(domain,local(dir,b));
}

// The stock usid property script reads /proc/usid. There is no Upstart
// daemon in the app, so publish the offline test device value locally.
extern char *strdup(const char *);
int LipcGetStringProperty(void *handle,const char *source,const char *prop,char **out){
    if(getenv("INK_SESSION") && source && prop && out &&
       !strcmp(source,"com.lab126.system") && !strcmp(prop,"usid")){
        *out=strdup("INKDROID00000001");
        return *out?0:-1;
    }
    int (*real)(void*,const char*,const char*,char**)=dlsym(NEXT,"LipcGetStringProperty");
    return real?real(handle,source,prop,out):-1;
}
MAP2(int,statfs,void*)
MAP2(int,statvfs,void*)

// The offline runtime has no registration daemon. Return the normal
// service-unavailable result immediately instead of retrying for 30 s.
int libreg_init(void){return 19;}

#include "progress.c"

// KPP Library asks appmgrd to start a local file. The stock manager waits
// for the Java framework. Route only our own catalog files to the KPP reader.
int LipcSetStringProperty(void *handle,const char *source,const char *prop,const char *value){
    int (*sendprop)(void*,const char*,const char*,const char*)=dlsym(NEXT,"LipcSetStringProperty");
    const char *prefix="file:///mnt/us/documents/";
    if(getenv("INK_SESSION") && source && prop && value &&
       !strcmp(source,"com.lab126.appmgrd") && !strcmp(prop,"start") &&
       !strncmp(value,prefix,strlen(prefix))){
        const char *key=value+strlen(prefix);
        int sample=!strcmp(key,"InkDroid.azw");
        unsigned len=0;
        while((key[len]>='0' && key[len]<='9') || (key[len]>='a' && key[len]<='f'))len++;
        if(sample || (len==32 && !strcmp(key+len,".azw"))){
            char params[320];
            snprintf(params,sizeof params,"{\"uri\":\"%s\",\"bookFormat\":\"mobi7\",\"openToPosition\":\"%u\",\"asin\":\"%.*s\",\"cdeType\":\"PDOC\"}",
                value,select_book(key),sample?10:32,sample?"INKDROID01":key);
            return sendprop(handle,"com.lab126.kppReader","openDocumentWithParams",params);
        }
    }
    return sendprop(handle,source,prop,value);
}

// IPCN cannot bind remote endpoints in this offline session. Preserve the
// original connection result and cap the wait for each absent service.
#define SYNC_CONNECT "_ZN7orpheus9framework4ipcf26IPCFClientConnectionHelper11syncConnectEj"
int connect_offline(void *,unsigned) __asm__(SYNC_CONNECT);
int connect_offline(void *client,unsigned timeout){
    int (*real)(void*,unsigned)=dlsym(NEXT,SYNC_CONNECT);
    return real(client,getenv("INK_SESSION") && timeout>1 ? 1 : timeout);
}

#ifdef INK_DBT
// Reject identity changes before glibc broadcasts setxid to every guest thread.
int setgroups(size_t count,const unsigned *groups){
    *__errno_location()=1;
    return -1;
}
#endif
