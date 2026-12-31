// SPDX-License-Identifier: GPL-3.0-or-later
// Run inside an empty temporary directory on the host.
#include <assert.h>
#include <fcntl.h>
#include <stdio.h>
#include <string.h>
#include <sys/stat.h>
#include <unistd.h>
#include <pthread.h>
#define INK_POSITION_TEST
static pthread_mutex_t storage=PTHREAD_MUTEX_INITIALIZER;
#define progress_lock (&storage)
#define renameat2(a,b,c,d,e) rename(b,d)
#include "../native/progress.c"

int main(void){
    assert(mkdir("offline",0700)==0);
    assert(select_book("a.azw")==0);
    record_page("{\"start_pos\":\"2004\",\"end_pos\":\"2205\"}");
    assert(select_book("b.azw")==0);
    record_page("{\"start_pos\":\"224\",\"end_pos\":\"436\"}");
    assert(select_book("a.azw")==2004);
    record_page("{\"start_pos\":\"808\",\"end_pos\":\"1007\"}");
    record_page("{\"start_pos\":\"0\",\"end_pos\":\"0\"}");
    record_page("{\"start_pos\":\"99\",\"end_pos\":\"10\"}");
    record_page("{\"start_pos\":\"2147483648\",\"end_pos\":\"2147483649\"}");
    record_page("{\"start_pos\":\"12\"}");
    assert(select_book("a.azw")==808);
    assert(select_book("b.azw")==224);
    FILE *fp=fopen("offline/a.azw.pos","w");
    assert(fp);
    fputs("88junk",fp);
    fclose(fp);
    assert(select_book("a.azw")==0);
    puts("Reading position checks passed");
}
