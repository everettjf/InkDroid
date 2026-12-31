// SPDX-License-Identifier: GPL-3.0-or-later
// KPP runs the catalog and reader in one process with one foreground book.
// Save the first visible MOBI byte offset on forward and backward turns.
#ifndef INK_POSITION_TEST
// glibc ARM Linux open flags. Host tests use the local fcntl.h.
#define O_CREAT 0100
#define O_TRUNC 01000
#define O_WRONLY 1
extern int read(int,void*,unsigned),write(int,const void*,unsigned),fsync(int);
extern int pthread_mutex_lock(void*),pthread_mutex_unlock(void*);
static unsigned progress_lock[16]; // zero-initialized glibc ARM mutex storage
#endif
static char current_path[80];
static unsigned current_pos;

static unsigned parse_offset(const char *p,char delimiter){
    unsigned result=0;
    if(!p || *p<'0' || *p>'9')return 0;
    while(*p>='0' && *p<='9'){
        if(result>214748364 || (result==214748364 && *p>'7'))return 0;
        result=result*10+(*p++-'0');
    }
    return *p==delimiter?result:0;
}

static unsigned select_book(const char *file){
    pthread_mutex_lock(progress_lock);
    snprintf(current_path,sizeof current_path,"offline/%s.pos",file);
    int fd=open(current_path,0);
    current_pos=0;
    if(fd>=0){
        char data[16]={0};
        int n=read(fd,data,sizeof data);
        if(n>0 && n<sizeof data)current_pos=parse_offset(data,0);
        close(fd);
    }
    unsigned pos=current_pos;
    pthread_mutex_unlock(progress_lock);
    return pos;
}

static void record_page(const char *json){
    static const char start_key[]="\"start_pos\":\"",end_key[]="\"end_pos\":\"";
    const char *start=strstr(json,start_key);
    const char *end=strstr(json,end_key);
    if(!start || !end)return;
    unsigned pos=parse_offset(start+sizeof start_key-1,'"'),last=parse_offset(end+sizeof end_key-1,'"');
    if(!pos || last<pos)return;
    pthread_mutex_lock(progress_lock);
    if(current_path[0] && pos!=current_pos){
        char tmp[96],buf[16];
        snprintf(tmp,sizeof tmp,"%s.tmp",current_path);
        int n=snprintf(buf,sizeof buf,"%u",pos);
        int fd=open(tmp,O_CREAT|O_TRUNC|O_WRONLY,0600);
        int ok=fd>=0 && write(fd,buf,n)==n && !fsync(fd);
        if(fd>=0)close(fd);
        if(ok && !renameat2(-100,tmp,-100,current_path,0))current_pos=pos;
        else dprintf(2,"Cannot persist Kindle reading position\n");
    }
    pthread_mutex_unlock(progress_lock);
}

#ifndef INK_POSITION_TEST
int LipcAddStringParam(void *event,const char *value){
    int (*add)(void*,const char*)=dlsym(NEXT,"LipcAddStringParam");
    if(event && value && strstr(value,"\"start_pos\"")){
        const char *(*name)(void*)=dlsym(NEXT,"LipcGetEventName");
        const char *kind=name?name(event):0;
        if(kind && !strcmp(kind,"updatePosition"))record_page(value);
    }
    return add(event,value);
}
#endif
