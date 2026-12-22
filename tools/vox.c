// Voxel-space terrain renderer: height + colour maps in, sky-less image + coverage mask out.
// usage: vox N height.f32 color.f32 W H camx camy camz horizon scale far out.f32 mask.u8
#include <stdio.h>
#include <stdlib.h>
#include <math.h>
int main(int argc,char**argv){
  int N=atoi(argv[1]);const char*hf=argv[2],*cf=argv[3];int W=atoi(argv[4]),H=atoi(argv[5]);
  float cx=atof(argv[6]),cy=atof(argv[7]),cz=atof(argv[8]),hor=atof(argv[9]),sc=atof(argv[10]),far=atof(argv[11]);
  float fogk=atof(argv[14]);float fr=atof(argv[15]),fg=atof(argv[16]),fb=atof(argv[17]);
  float*h=malloc(sizeof(float)*N*N),*c=malloc(sizeof(float)*N*N*3);
  FILE*f=fopen(hf,"rb");fread(h,4,(size_t)N*N,f);fclose(f);f=fopen(cf,"rb");fread(c,4,(size_t)N*N*3,f);fclose(f);
  float*img=calloc((size_t)W*H*3,4);unsigned char*m=calloc((size_t)W*H,1);int*yb=malloc(sizeof(int)*W);
  for(int i=0;i<W;i++)yb[i]=H;
  float fov=1.0f; // half-width of the view at distance 1
  for(float z=1.0f;z<far;z+=(z<300?0.25f:z*0.0012f)){
    float lx=-fov*z,rx=fov*z,dx=(rx-lx)/W;float px=cx+lx,py=cy+z;
    for(int i=0;i<W;i++,px+=dx){
      // bilinear height & colour
      float fx=px,fy=py;if(fx<0||fy<0||fx>=N-1||fy>=N-1)continue;
      int x0=(int)fx,y0=(int)fy;float tx=fx-x0,ty=fy-y0;int k=y0*N+x0;
      float hh=h[k]*(1-tx)*(1-ty)+h[k+1]*tx*(1-ty)+h[k+N]*(1-tx)*ty+h[k+N+1]*tx*ty;
      int ys=(int)((cz-hh)/z*sc+hor);if(ys<0)ys=0;
      if(ys<yb[i]){
        float col[3];for(int ch=0;ch<3;ch++){float*cc=c+ch;col[ch]=cc[k*3]*(1-tx)*(1-ty)+cc[(k+1)*3]*tx*(1-ty)+cc[(k+N)*3]*(1-tx)*ty+cc[(k+N+1)*3]*tx*ty;}
        float fog=1-expf(-z*fogk);col[0]=col[0]*(1-fog)+fr*fog;col[1]=col[1]*(1-fog)+fg*fog;col[2]=col[2]*(1-fog)+fb*fog;
        for(int y=ys;y<yb[i];y++){float*p=img+((size_t)y*W+i)*3;p[0]=col[0];p[1]=col[1];p[2]=col[2];m[(size_t)y*W+i]=255;}
        yb[i]=ys;
      }
    }
  }
  f=fopen(argv[12],"wb");fwrite(img,4,(size_t)W*H*3,f);fclose(f);f=fopen(argv[13],"wb");fwrite(m,1,(size_t)W*H,f);fclose(f);return 0;
}
