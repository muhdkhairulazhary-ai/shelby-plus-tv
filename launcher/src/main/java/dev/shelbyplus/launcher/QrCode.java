package dev.shelbyplus.launcher;

import java.util.Arrays;

/**
 * A QR Code in byte mode, enough to turn a short URL into a scannable square. Adapted from Nayuki's
 * public-domain QR-Code-generator (https://www.nayuki.io/page/qr-code-generator-library), trimmed to
 * byte segments. {@link #module(int,int)} is true for a dark cell. Tested against known vectors.
 */
final class QrCode {
    /** Error-correction level. Higher survives more smudging but holds less data. */
    enum Ecc {
        LOW(1),MEDIUM(0),QUARTILE(3),HIGH(2);
        final int bits;Ecc(int b){bits=b;}
    }

    final int size;
    private final boolean[][] modules;

    private QrCode(int version,Ecc ecl,byte[] dataCodewords,int mask){
        size=version*4+17;
        modules=new boolean[size][size];
        boolean[][] isFunction=new boolean[size][size];
        drawFunctionPatterns(version,ecl,isFunction);
        byte[] allCodewords=addEccAndInterleave(version,ecl,dataCodewords);
        drawCodewords(allCodewords,isFunction);
        if(mask==-1){int min=Integer.MAX_VALUE;for(int i=0;i<8;i++){applyMask(i,isFunction);int p=penalty();if(p<min){mask=i;min=p;}applyMask(i,isFunction);}}
        applyMask(mask,isFunction);
        drawFormatBits(ecl,mask,isFunction);
    }

    boolean module(int x,int y){return x>=0&&x<size&&y>=0&&y<size&&modules[y][x];}

    /** Smallest QR that fits {@code text} as UTF-8 at the given level, or null if it will not fit version 40. */
    static QrCode of(String text,Ecc ecl){
        byte[] data=text.getBytes(java.nio.charset.StandardCharsets.UTF_8);
        for(int version=1;version<=40;version++){
            int capacityBits=(numDataCodewords(version,ecl))*8;
            int need=4+8+data.length*8; // byte-mode header + char-count (<=16 bits for small versions) + data
            int ccBits=version<10?8:16;
            need=4+ccBits+data.length*8;
            if(need<=capacityBits){
                BitBuffer bb=new BitBuffer();
                bb.appendBits(4,4); // byte mode
                bb.appendBits(data.length,ccBits);
                for(byte b:data)bb.appendBits(b&0xFF,8);
                // terminator + padding
                int dataCapacityBits=numDataCodewords(version,ecl)*8;
                bb.appendBits(0,Math.min(4,dataCapacityBits-bb.len));
                bb.appendBits(0,(8-bb.len%8)%8);
                for(int pad=0xEC;bb.len<dataCapacityBits;pad^=0xEC^0x11)bb.appendBits(pad,8);
                byte[] dataCodewords=new byte[bb.len/8];
                for(int i=0;i<bb.len;i++)if(bb.get(i))dataCodewords[i>>>3]|=1<<(7-(i&7));
                return new QrCode(version,ecl,dataCodewords,-1);
            }
        }
        return null;
    }

    // ---- function patterns ----
    private void drawFunctionPatterns(int version,Ecc ecl,boolean[][] isFn){
        for(int i=0;i<size;i++){setFn(6,i,i%2==0,isFn);setFn(i,6,i%2==0,isFn);}
        drawFinder(3,3,isFn);drawFinder(size-4,3,isFn);drawFinder(3,size-4,isFn);
        int[] align=alignPositions(version);
        for(int i=0;i<align.length;i++)for(int j=0;j<align.length;j++){
            if((i==0&&j==0)||(i==0&&j==align.length-1)||(i==align.length-1&&j==0))continue;
            drawAlignment(align[i],align[j],isFn);
        }
        drawFormatBits(ecl,0,isFn); // reserve
        drawVersion(version,isFn);
    }
    private void drawFinder(int cx,int cy,boolean[][] isFn){
        for(int dy=-4;dy<=4;dy++)for(int dx=-4;dx<=4;dx++){
            int dist=Math.max(Math.abs(dx),Math.abs(dy)),xx=cx+dx,yy=cy+dy;
            if(xx>=0&&xx<size&&yy>=0&&yy<size)setFn(xx,yy,dist!=2&&dist!=4,isFn);
        }
    }
    private void drawAlignment(int cx,int cy,boolean[][] isFn){
        for(int dy=-2;dy<=2;dy++)for(int dx=-2;dx<=2;dx++)setFn(cx+dx,cy+dy,Math.max(Math.abs(dx),Math.abs(dy))!=1,isFn);
    }
    private void drawFormatBits(Ecc ecl,int mask,boolean[][] isFn){
        int data=ecl.bits<<3|mask,rem=data;
        for(int i=0;i<10;i++)rem=(rem<<1)^((rem>>>9)*0x537);
        int bits=(data<<10|rem)^0x5412;
        for(int i=0;i<=5;i++)setFn(8,i,getBit(bits,i),isFn);
        setFn(8,7,getBit(bits,6),isFn);setFn(8,8,getBit(bits,7),isFn);setFn(7,8,getBit(bits,8),isFn);
        for(int i=9;i<15;i++)setFn(14-i,8,getBit(bits,i),isFn);
        for(int i=0;i<8;i++)setFn(size-1-i,8,getBit(bits,i),isFn);
        for(int i=8;i<15;i++)setFn(8,size-15+i,getBit(bits,i),isFn);
        setFn(8,size-8,true,isFn);
    }
    private void drawVersion(int version,boolean[][] isFn){
        if(version<7)return;
        int rem=version;for(int i=0;i<12;i++)rem=(rem<<1)^((rem>>>11)*0x1F25);
        int bits=version<<12|rem;
        for(int i=0;i<18;i++){boolean bit=getBit(bits,i);int a=size-11+i%3,b=i/3;setFn(a,b,bit,isFn);setFn(b,a,bit,isFn);}
    }
    private void setFn(int x,int y,boolean dark,boolean[][] isFn){if(x>=0&&x<size&&y>=0&&y<size){modules[y][x]=dark;isFn[y][x]=true;}}

    // ---- data ----
    private void drawCodewords(byte[] data,boolean[][] isFn){
        int i=0;
        for(int right=size-1;right>=1;right-=2){
            if(right==6)right=5;
            for(int vert=0;vert<size;vert++){
                for(int j=0;j<2;j++){
                    int x=right-j,upward=((right+1)&2)==0?1:0,y=upward==1?size-1-vert:vert;
                    if(!isFn[y][x]&&i<data.length*8){modules[y][x]=getBit(data[i>>>3],7-(i&7));i++;}
                }
            }
        }
    }
    private void applyMask(int mask,boolean[][] isFn){
        for(int y=0;y<size;y++)for(int x=0;x<size;x++){
            if(isFn[y][x])continue;boolean invert;
            switch(mask){
                case 0:invert=(x+y)%2==0;break;case 1:invert=y%2==0;break;case 2:invert=x%3==0;break;
                case 3:invert=(x+y)%3==0;break;case 4:invert=(x/3+y/2)%2==0;break;case 5:invert=x*y%2+x*y%3==0;break;
                case 6:invert=(x*y%2+x*y%3)%2==0;break;default:invert=((x+y)%2+x*y%3)%2==0;break;
            }
            if(invert)modules[y][x]^=true;
        }
    }
    private int penalty(){
        int p=0;
        for(int y=0;y<size;y++){boolean run=modules[y][0];int n=1;for(int x=1;x<size;x++){if(modules[y][x]==run)n++;else{if(n>=5)p+=n-2;run=modules[y][x];n=1;}}if(n>=5)p+=n-2;}
        for(int x=0;x<size;x++){boolean run=modules[0][x];int n=1;for(int y=1;y<size;y++){if(modules[y][x]==run)n++;else{if(n>=5)p+=n-2;run=modules[y][x];n=1;}}if(n>=5)p+=n-2;}
        for(int y=0;y<size-1;y++)for(int x=0;x<size-1;x++)if(modules[y][x]==modules[y][x+1]&&modules[y][x]==modules[y+1][x]&&modules[y][x]==modules[y+1][x+1])p+=3;
        int dark=0;for(boolean[] row:modules)for(boolean b:row)if(b)dark++;
        int total=size*size,k=(Math.abs(dark*20-total*10)+total-1)/total-1;p+=Math.max(0,k)*10;
        return p;
    }

    // ---- Reed-Solomon ----
    private static byte[] addEccAndInterleave(int version,Ecc ecl,byte[] data){
        int numBlocks=NUM_BLOCKS[ecl.ordinal()][version],blockEccLen=ECC_PER_BLOCK[ecl.ordinal()][version];
        int rawCodewords=rawDataModules(version)/8,numShort=numBlocks-rawCodewords%numBlocks,shortLen=rawCodewords/numBlocks;
        byte[][] blocks=new byte[numBlocks][];byte[] rsDiv=reedSolomonDivisor(blockEccLen);
        for(int i=0,k=0;i<numBlocks;i++){
            int datLen=shortLen-blockEccLen+(i<numShort?0:1);
            byte[] dat=Arrays.copyOfRange(data,k,k+datLen);k+=datLen;
            byte[] block=Arrays.copyOf(dat,shortLen+1);
            byte[] ecc=reedSolomonRemainder(dat,rsDiv);
            System.arraycopy(ecc,0,block,block.length-blockEccLen,blockEccLen);
            blocks[i]=block;
        }
        byte[] result=new byte[rawCodewords];
        for(int i=0,k=0;i<blocks[0].length;i++)for(int j=0;j<numBlocks;j++){
            if(i!=shortLen-blockEccLen||j>=numShort){result[k++]=blocks[j][i];}
        }
        return result;
    }
    private static byte[] reedSolomonDivisor(int degree){
        byte[] result=new byte[degree];result[degree-1]=1;int root=1;
        for(int i=0;i<degree;i++){for(int j=0;j<result.length;j++){result[j]=(byte)gfMul(result[j]&0xFF,root);if(j+1<result.length)result[j]^=result[j+1];}root=gfMul(root,2);}
        return result;
    }
    private static byte[] reedSolomonRemainder(byte[] data,byte[] divisor){
        byte[] result=new byte[divisor.length];
        for(byte b:data){int factor=(b^result[0])&0xFF;System.arraycopy(result,1,result,0,result.length-1);result[result.length-1]=0;for(int i=0;i<result.length;i++)result[i]^=(byte)gfMul(divisor[i]&0xFF,factor);}
        return result;
    }
    private static int gfMul(int x,int y){int z=0;for(int i=7;i>=0;i--){z=(z<<1)^((z>>>7)*0x11D);z^=((y>>>i)&1)*x;}return z&0xFF;}

    // ---- tables / helpers ----
    private static int numDataCodewords(int version,Ecc ecl){return rawDataModules(version)/8-ECC_PER_BLOCK[ecl.ordinal()][version]*NUM_BLOCKS[ecl.ordinal()][version];}
    /** Total data-bearing modules (bits) for a version, exactly as Nayuki computes it. */
    private static int rawDataModules(int version){
        int result=(16*version+128)*version+64;
        if(version>=2){int numAlign=version/7+2;result-=(25*numAlign-10)*numAlign-55;if(version>=7)result-=36;}
        return result;
    }
    private static int[] alignPositions(int version){
        if(version==1)return new int[0];
        int num=version/7+2,step=version==32?26:(version*4+num*2+1)/(num*2-2)*2;
        int[] pos=new int[num];pos[0]=6;for(int i=num-1,p=version*4+10;i>=1;i--,p-=step)pos[i]=p;return pos;
    }
    private static boolean getBit(int x,int i){return ((x>>>i)&1)!=0;}

    private static final class BitBuffer{
        int[] data=new int[64];int len;
        boolean get(int i){return ((data[i>>>5]>>>(31-(i&31)))&1)!=0;}
        void appendBits(int val,int n){for(int i=n-1;i>=0;i--){int bit=(val>>>i)&1,wi=len>>>5;if(wi>=data.length)data=Arrays.copyOf(data,data.length*2);data[wi]|=bit<<(31-(len&31));len++;}}
    }

    // ECC codewords per block and block counts, indexed [eccLevel][version]; version 0 unused.
    private static final byte[][] ECC_PER_BLOCK={
        {-1,7,10,15,20,26,18,20,24,30,18,20,24,26,30,22,24,28,30,28,28,28,28,30,30,26,28,30,30,30,30,30,30,30,30,30,30,30,30,30,30},
        {-1,10,16,26,18,24,16,18,22,22,26,30,22,22,24,24,28,28,26,26,26,26,28,28,28,28,28,28,28,28,28,28,28,28,28,28,28,28,28,28,28},
        {-1,13,22,18,26,18,24,18,22,20,24,28,26,24,20,30,24,28,28,26,30,28,30,30,30,30,28,30,30,30,30,30,30,30,30,30,30,30,30,30,30},
        {-1,17,28,22,16,22,28,26,26,24,28,24,28,22,24,24,30,28,28,26,28,30,24,30,30,30,30,30,30,30,30,30,30,30,30,30,30,30,30,30,30}};
    private static final byte[][] NUM_BLOCKS={
        {-1,1,1,1,1,1,2,2,2,2,4,4,4,4,4,6,6,6,6,7,8,8,9,9,10,12,12,12,13,14,15,16,17,18,19,19,20,21,22,24,25},
        {-1,1,1,1,2,2,4,4,4,5,5,5,8,9,9,10,10,11,13,14,16,17,17,18,20,21,23,25,26,28,29,31,33,35,37,38,40,43,45,47,49},
        {-1,1,1,2,2,4,4,6,6,8,8,8,10,12,16,12,17,16,18,21,20,23,23,25,27,29,34,34,35,38,40,43,45,48,51,53,56,59,62,65,68},
        {-1,1,1,2,4,4,4,5,6,8,8,11,11,16,16,18,16,19,21,25,25,25,34,30,32,35,37,40,42,45,48,51,54,57,60,63,66,70,74,77,81}};
}
