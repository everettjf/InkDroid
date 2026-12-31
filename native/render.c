// SPDX-License-Identifier: GPL-3.0-or-later
// Small ARM hard-float client of the firmware's Foxit Embedded PDF SDK.
// Build against the guest libc, never the Android C library.
typedef unsigned int u32;
typedef struct File File;
struct File {
    u32 (*size)(File *);
    int (*read)(File *, void *, u32, u32);
    void *user;
};
extern int open(const char *,int,...), close(int), read(int,void *,u32), write(int,const void *,u32);
extern int pread(int,void *,u32,int), lseek(int,int,int), dprintf(int,const char *,...);
extern void *malloc(u32), *memset(void *,int,u32);
extern void _exit(int) __attribute__((noreturn));
extern int FPDFEMB_InitFixedMemory(void *,int,void *);
extern int FPDFEMB_StartLoadDocument(File *,const char *,void **,void *);
extern int FPDFEMB_GetPageCount(void *);
extern int FPDFEMB_LoadPage(void *,int,void **);
extern int FPDFEMB_GetPageSize(void *,int *,int *);
extern int FPDFEMB_StartParse(void *,int,void *);
extern int FPDFEMB_CreateDIB(int,int,int,void *,int,void **);
extern int FPDFEMB_StartRender(void *,void *,int,int,int,int,int,int,void *,void *);
extern void FPDFEMB_ClosePage(void *), FPDFEMB_DestroyDIB(void *);
static int fd;
static u32 length;
static u32 size(File *unused) { return length; }
static int block(File *unused,void *dst,u32 off,u32 n) {
    return off<=length && n<=length-off && pread(fd,dst,n,off)==(int)n ? 0 : 1;
}
static void send(const void *data,u32 len) {
    while (len) {
        int n=write(1,data,len);
        if (n<=0) _exit(2);
        data=(const char *)data+n;
        len-=n;
    }
}
#define CHECK(call) do { int r=(call); if (r) {dprintf(2,#call " returned %d\n",r); _exit(3);} } while(0)
void _start(void) {
    fd=open("book.pdf",0);
    if (fd<0 || (length=lseek(fd,0,2))>128*1024*1024u) _exit(4);
    File file={size,block,0};
    void *heap=malloc(48<<20),*doc=0;
    if (!heap) _exit(5);
    CHECK(FPDFEMB_InitFixedMemory(heap,48<<20,0));
    CHECK(FPDFEMB_StartLoadDocument(&file,0,&doc,0));
    int count=FPDFEMB_GetPageCount(doc);
    dprintf(2,"Kindle PDF engine: %d pages\n",count);
    send(&count,4);
    enum { W=1080, H=1440 };
    unsigned char *pixels=malloc(W*H*4);
    if (!pixels) _exit(6);
    unsigned char request[4];
    for (;;) {
        for (int i=0;i<4;i++) if (read(0,request+i,1)!=1) _exit(0);
        unsigned index=(unsigned)request[0]<<24|request[1]<<16|request[2]<<8|request[3];
        if (index>=(unsigned)count) _exit(7);
        void *page=0,*dib=0;
        int w=0,h=0;
        CHECK(FPDFEMB_LoadPage(doc,index,&page));
        CHECK(FPDFEMB_GetPageSize(page,&w,&h));
        if (w<=0 || h<=0) _exit(8);
        CHECK(FPDFEMB_StartParse(page,0,0));
        memset(pixels,255,W*H);
        CHECK(FPDFEMB_CreateDIB(W,H,4,pixels,W,&dib));
        int width=W,height=H;
        if ((double)w*H>(double)h*W) height=(double)h*W/w;
        else width=(double)w*H/h;
        CHECK(FPDFEMB_StartRender(dib,page,(W-width)/2,(H-height)/2,width,height,0,0,0,0));
        send(pixels,W*H);
        FPDFEMB_DestroyDIB(dib);
        FPDFEMB_ClosePage(page);
    }
}
