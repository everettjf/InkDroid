// SPDX-License-Identifier: GPL-3.0-or-later
// ARM32 process host. Only maps the verified PW6 glibc interpreter.
// Guest syscalls use the Android kernel. Unsupported calls stay denied.
#include <elf.h>
#include <errno.h>
#include <fcntl.h>
#include <signal.h>
#include <stdint.h>
#include <stdio.h>
#include <stdlib.h>
#include <string.h>
#include <sys/auxv.h>
#include <sys/mman.h>
#include <sys/stat.h>
#include <ucontext.h>
#include <unistd.h>
#include <linux/filter.h>
#include <linux/seccomp.h>
#include <stddef.h>
#include <sys/prctl.h>
#include <sys/socket.h>
#include <sys/syscall.h>

static void trace_fault(int signum, siginfo_t *info, void *ctx) {
    char msg[]="Fault PC=00000000 address=00000000\n";
    unsigned pc=((ucontext_t *)ctx)->uc_mcontext.arm_pc;
    unsigned addr=(unsigned)info->si_addr;
    for(int i=0;i<8;i++) {
        msg[16-i]="0123456789abcdef"[pc&15];
        msg[33-i]="0123456789abcdef"[addr&15];
        pc>>=4; addr>>=4;
    }
    write(2,msg,sizeof(msg)-1);
    unsigned lr=((ucontext_t *)ctx)->uc_mcontext.arm_lr;
    char link[]="LR=00000000\n";
    for(int i=0;i<8;i++){link[10-i]="0123456789abcdef"[lr&15];lr>>=4;}
    write(2,link,sizeof link-1);
    _exit(128+signum);
}

static void unsupported(int signo, siginfo_t *info, void *ctx) {
    // No bionic TLS after glibc has installed its own thread pointer.
    if (info->si_code != SYS_SECCOMP) _exit(159);
    unsigned n = info->si_syscall;
    static unsigned seen[512];
    if (n>=512 || seen[n]++) {
        ((ucontext_t *)ctx)->uc_mcontext.arm_r0 = -ENOSYS;
        return;
    }
    char msg[] = "Unsupported ARM syscall 0000\n";
    for (int i=27; i>=24; --i) { msg[i]='0'+n%10; n/=10; }
    write(2,msg,sizeof(msg)-1);
    ((ucontext_t *)ctx)->uc_mcontext.arm_r0 = -ENOSYS;
}

static void fail(const char *s) { perror(s); exit(126); }
static void require(int ok) { if (!ok) { errno=ENOEXEC; fail("PW6 interpreter"); } }

// The Android installer needs INTERNET. Limit guest socket creation to
// local IPC, so the reader retains its offline behavior after setup.
static void offline(void) {
    struct sock_filter rules[]={
        BPF_STMT(BPF_LD|BPF_W|BPF_ABS,offsetof(struct seccomp_data,nr)),
        BPF_JUMP(BPF_JMP|BPF_JEQ|BPF_K,__NR_socket,0,2),
        BPF_STMT(BPF_LD|BPF_W|BPF_ABS,offsetof(struct seccomp_data,args[0])),
        BPF_JUMP(BPF_JMP|BPF_JEQ|BPF_K,AF_UNIX,0,1),
        BPF_STMT(BPF_RET|BPF_K,SECCOMP_RET_ALLOW),
        BPF_STMT(BPF_RET|BPF_K,SECCOMP_RET_ERRNO|EACCES),
    };
    struct sock_fprog filter={sizeof rules/sizeof rules[0],rules};
    if(prctl(PR_SET_NO_NEW_PRIVS,1,0,0,0) ||
       prctl(PR_SET_SECCOMP,SECCOMP_MODE_FILTER,&filter,0,0))fail("offline");
}

int main(int argc, char **argv, char **envp) {
    if(getenv("INK_OFFLINE"))offline();
    // Bound the lifetime of non-interactive boot probes, never the PDF session.
    if (!getenv("INK_READER") && !getenv("INK_SESSION")) alarm(15);
    require(argc>=3 && getpagesize()==4096);
    int fd=open(argv[1],O_RDONLY|O_CLOEXEC);
    if (fd<0) fail("open interpreter");
    struct stat st;
    if (fstat(fd,&st)<0) fail("stat");
    require(st.st_size>4096 && st.st_size<1024*1024);
    Elf32_Ehdr *eh=mmap(NULL,4096,PROT_READ,MAP_PRIVATE,fd,0);
    if (eh==MAP_FAILED) fail("ELF header");
    require(!memcmp(eh->e_ident,ELFMAG,SELFMAG) && eh->e_machine==EM_ARM &&
            eh->e_type==ET_DYN && eh->e_ident[EI_CLASS]==ELFCLASS32 &&
            eh->e_phentsize==sizeof(Elf32_Phdr) && eh->e_phoff<4096 &&
            eh->e_phnum*sizeof(Elf32_Phdr)<=4096-eh->e_phoff);
    Elf32_Phdr *ph=(Elf32_Phdr *)((char*)eh+eh->e_phoff);
    unsigned char *area=mmap(NULL,0x110000,PROT_NONE,MAP_PRIVATE|MAP_ANONYMOUS,-1,0);
    if (area==MAP_FAILED) fail("reserve");
    uintptr_t base=((uintptr_t)area+65535)&~65535u;
    int entry_ok=0;
    for (int i=0;i<eh->e_phnum;i++) {
        Elf32_Phdr p=ph[i];
        if (p.p_type!=PT_LOAD) continue;
        unsigned off=p.p_offset&4095, len=off+p.p_filesz;
        require(p.p_vaddr<0x100000 && p.p_memsz<=0x100000-p.p_vaddr &&
                p.p_filesz<=p.p_memsz && (uint64_t)p.p_offset+p.p_filesz<=(uint64_t)st.st_size &&
                off==(p.p_vaddr&4095) && (p.p_flags==(PF_R|PF_X)||p.p_flags==(PF_R|PF_W)));
        int exec=p.p_flags&PF_X;
        if (exec && eh->e_entry>=p.p_vaddr && eh->e_entry-p.p_vaddr<p.p_filesz) entry_ok=1;
        unsigned char *at=(unsigned char *)(base+p.p_vaddr-off);
        if (mmap(at,len,PROT_READ|(exec?PROT_EXEC:PROT_WRITE),MAP_PRIVATE|MAP_FIXED,fd,p.p_offset-off)==MAP_FAILED)
            fail("load segment");
        if (p.p_memsz>p.p_filesz) {
            require(!exec && off+p.p_memsz<=((len+4095)&~4095u));
            memset(at+len,0,((len+4095)&~4095u)-len);
        }
    }
    close(fd);
    require(entry_ok);
    uintptr_t entry=base+eh->e_entry;
    uintptr_t *sp=mmap(NULL,8*1024*1024,PROT_READ|PROT_WRITE,MAP_PRIVATE|MAP_ANONYMOUS,-1,0);
    if (sp==MAP_FAILED) fail("stack");
    sp+=(8*1024*1024-16384)/sizeof(*sp);
    uintptr_t *arg=sp;
    *arg++=argc-1;
    for (int i=1;i<argc;i++) *arg++=(uintptr_t)argv[i];
    *arg++=0;
    char **e=envp;
    while (*e) *arg++=(uintptr_t)*e++;
    *arg++=0;
    for (Elf32_auxv_t *a=(Elf32_auxv_t *)(e+1);a->a_type;a++) {
        unsigned v=a->a_un.a_val;
        switch (a->a_type) {
        case AT_PHDR: v=base+eh->e_phoff; break;
        case AT_PHNUM: v=eh->e_phnum; break;
        case AT_PHENT: v=eh->e_phentsize; break;
        case AT_BASE: v=0; break;
        case AT_ENTRY: v=entry; break;
        case AT_EXECFN: v=(uintptr_t)argv[1]; break;
        }
        *arg++=a->a_type; *arg++=v;
    }
    *arg++=AT_NULL; *arg=0;
    struct sigaction sa={0};
    sa.sa_sigaction=unsupported;
    sa.sa_flags=SA_SIGINFO;
    if (sigaction(SIGSYS,&sa,NULL)<0) fail("SIGSYS");
    sa.sa_sigaction=trace_fault;
    sigaction(SIGSEGV,&sa,NULL);
    sigaction(SIGBUS,&sa,NULL);
    sigaction(SIGILL,&sa,NULL);

    sigaction(SIGFPE,&sa,NULL);

    __asm__ volatile("mov sp,%0\n bx %1" :: "r"(sp),"r"(entry):"memory");
    __builtin_unreachable();
}
