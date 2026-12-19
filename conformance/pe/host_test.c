#include <stdio.h>
#include "../../app/src/main/c/pe_loader.h"
int main(int argc,char**argv){
 if(argc<2){puts("usage: host_test file.exe");return 2;}
 int rc=-1; char e[128]={0};
 int r=pureshell_pe_run_file(argv[1],&rc,e,sizeof e);
 printf("pe_run=%d exit=%d err=%s\n",r,rc,e);
 if(r==0&&rc==42){puts("PASS");return 0;}
 puts("FAIL");return 1;
}
