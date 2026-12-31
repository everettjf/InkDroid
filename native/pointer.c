// SPDX-License-Identifier: GPL-3.0-or-later
// Private X11 connection. Touch packets contain little-endian (action,x,y).
extern void *XOpenDisplay(const char *);
extern int XTestFakeMotionEvent(void *,int,int,int,unsigned long);
extern int XTestFakeButtonEvent(void *,unsigned,int,unsigned long);
extern int XFlush(void *),XCloseDisplay(void *),read(int,void *,unsigned);
extern void _exit(int) __attribute__((noreturn));
// The reader subscribes to the volume service on the private bus.
extern void *LipcOpen(const char *);
extern int LipcRegisterIntProperty(void *,const char *,
    unsigned (*)(void *,const char *,int *,void *),void *,void *);
extern char *getenv(const char *);
extern int atoi(const char *);
static unsigned available(void *handle,const char *key,int *value,void *ctx){
    *value=atoi((const char*)ctx);
    return 0;
}
typedef unsigned long Window;
extern int XSetWindowBackground(void *,Window,unsigned long);
extern int XClearWindow(void *,Window);
extern Window XDefaultRootWindow(void *);
extern int XQueryTree(void*,Window,Window*,Window*,Window**,unsigned*);
extern int XMoveWindow(void*,Window,int,int),XFetchName(void*,Window,char**),XFree(void*);
extern void *XSetErrorHandler(int (*)(void*,void*));
extern char *strstr(const char*,const char*);
struct pollfd { int fd; short events,revents; };
extern int poll(struct pollfd*,unsigned,int);
static int stale(void *d,void *error){return 0;}
static void arrange(void *d){
    Window root,parent,*children=0;unsigned count=0;
    if(!XQueryTree(d,XDefaultRootWindow(d),&root,&parent,&children,&count))return;
    for(unsigned i=0;i<count;i++){
        char *name=0;
        if(!XFetchName(d,children[i],&name) || !name)continue;
        if(strstr(name,"N:bottomBar_"))XMoveWindow(d,children[i],0,1440);
        XFree(name);
    }
    if(children)XFree(children);
    XFlush(d);
}
void _start(void){
    void *d=XOpenDisplay(0);
    if(!d)_exit(1);
    XSetErrorHandler(stale);
    XSetWindowBackground(d,XDefaultRootWindow(d),0xffffff);
    XClearWindow(d,XDefaultRootWindow(d));
    void *volume=LipcOpen("com.lab126.volumd");
    const char *space=getenv("INK_AVAILABLE_KIB");
    if(volume && space)
        LipcRegisterIntProperty(volume,"userstoreFreeSpace",available,0,(void*)space);
    arrange(d);
    struct pollfd input={0,1,0};
    int event[3],pos=0;
    for(;;){
        if(poll(&input,1,500)==0){arrange(d);continue;}
        int n=read(0,(char*)event+pos,sizeof event-pos);
        if(n<=0)break;
        pos+=n;
        if(pos!=sizeof event)continue;
        pos=0;
        XTestFakeMotionEvent(d,0,event[1],event[2],0);
        if(event[0]!=2)XTestFakeButtonEvent(d,1,event[0]==0,0);
        XFlush(d);
    }
    XCloseDisplay(d);
    _exit(0);
}
