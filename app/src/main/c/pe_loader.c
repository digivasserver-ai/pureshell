#include "pe_loader.h"
#include <stdio.h>
#include <stdlib.h>
#include <string.h>
#include <stdint.h>
#include <sys/mman.h>
static uint16_t r16(const unsigned char*p){uint16_t v;memcpy(&v,p,2);return v;}
static uint32_t r32(const unsigned char*p){uint32_t v;memcpy(&v,p,4);return v;}
static uint64_t r64(const unsigned char*p){uint64_t v;memcpy(&v,p,8);return v;}
static int fail(char*e,size_t n,const char*m){if(e&&n)snprintf(e,n,"%s",m);return -1;}
int pureshell_pe_run_file(const char*path,int*out_rc,char*err,size_t errlen){
 FILE*f=fopen(path,"rb"); if(!f)return fail(err,errlen,"cannot open file");
 fseek(f,0,SEEK_END); long n=ftell(f); fseek(f,0,SEEK_SET);
 unsigned char*b=malloc(n?(size_t)n:1); if(!b){fclose(f);return fail(err,errlen,"oom");}
 if(n<64||fread(b,1,(size_t)n,f)!=(size_t)n){fclose(f);free(b);return fail(err,errlen,"read");}
 fclose(f);
 uint32_t e=r32(b+0x3c);
 if(e+(uint32_t)24>(uint32_t)n||memcmp(b+e,"PE\0\0",4)){free(b);return fail(err,errlen,"no PE sig");}
 unsigned char*pe=b+e;
 if(r16(pe+4)!=0xAA64){free(b);return fail(err,errlen,"not ARM64 (machine!=0xAA64)");}
 uint16_t nsec=r16(pe+6),osz=r16(pe+20);
 unsigned char*o=pe+24;
 if(r16(o)!=0x20b){free(b);return fail(err,errlen,"not PE32+");}
 uint32_t ep=r32(o+16),size=r32(o+56);
 uint64_t base=r64(o+24);
 if(r32(o+112+8)){free(b);return fail(err,errlen,"imports not supported yet");}
 unsigned char*img=mmap((void*)(uintptr_t)base,size,PROT_READ|PROT_WRITE|PROT_EXEC,
   MAP_PRIVATE|MAP_ANONYMOUS|MAP_FIXED,-1,0);
 if(img==MAP_FAILED){free(b);return fail(err,errlen,"mmap at imagebase failed");}
 memcpy(img,b,r32(o+60)>size?size:r32(o+60));
 unsigned char*sh=o+osz;
 for(uint16_t i=0;i<nsec;i++){unsigned char*s=sh+i*40;uint32_t va=r32(s+12),rs=r32(s+16),ro=r32(s+20);
  if(rs&&va+rs<=size)memcpy(img+va,b+ro,rs);}
 __builtin___clear_cache((char*)img,(char*)(img+size));
 int(*fn)(void)=(int(*)(void))(img+ep);
 int rv=fn(); if(out_rc)*out_rc=rv;
 free(b); return 0;
}
