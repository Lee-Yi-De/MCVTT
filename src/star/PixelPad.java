package star;
import static star.Client.*;
import static star.Desk.*;
import static star.Artwork.*;
import static java.lang.Math.*;
import java.util.*;

final class PixelPad {
    static final int[] PAL={
        0xff101827,0xff33455b,0xff71849e,0xffbdd1e0,0xffffffff,0xffffeac0,0xffce9361,0xff6f432f,
        0xff711d3b,0xffc93850,0xffff645d,0xffffa279,0xffee782e,0xffffbe52,0xffffe679,0xffafb02e,
        0xff173f39,0xff288663,0xff58c179,0xffb3ef86,0xff0d6e7b,0xff3fc8be,0xff72f0dc,0xffb8f7f5,
        0xff1e346f,0xff3764ac,0xff639aff,0xffa1d9ff,0xff513278,0xff9560d2,0xffda68c2,0xffffbddc};
    final Desk d;final Folio f;
    PixelPad(Desk desk,Folio folio){d=desk;f=folio;}
    int[] pixels=new int[256];int color=PAL[21],tool,cell,x0=10,y0=51,last=-1;
    boolean dirty,mirror;
    String stamp;
    final ArrayDeque<int[]> past=new ArrayDeque<>(),future=new ArrayDeque<>();
    void start(){
        f.inspect();if(!f.held()){tell("請手持角色卡再打開畫板");return;}
        stamp=RoleCard.stamp(f.stack());String data=RoleCard.art(f.stack());
        try{pixels=data.isEmpty()?new int[256]:decode(data);}catch(RuntimeException e){pixels=new int[256];}
        past.clear();future.clear();dirty=false;tool=0;last=-1;mirror=false;f.edit=0;
        d.go(11);d.field.setMaxLength(7);
    }
    void save(){past.addLast(pixels.clone());if(past.size()>40)past.removeFirst();future.clear();dirty=true;d.confirm="";}
    void undo(boolean redo){
        var from=redo?future:past;var to=redo?past:future;
        if(!from.isEmpty()){to.addLast(pixels);pixels=from.removeLast();dirty=true;d.confirm="";}
    }
    void put(int i,int c){pixels[i]=c;if(mirror)pixels[(i/N)*N+N-1-i%N]=c;}
    boolean mouse(int x,int y,int b,boolean drag){
        int i=(x-x0),j=(y-y0);
        if(cell<=0||i<0||i>=N*cell||j<0||j>=N*cell){last=-1;return false;}
        i/=cell;j/=cell;int pos=i+j*N;
        if(!drag){last=-1;
            if(b==2||tool==3&&b==0){if(pixels[pos]!=0){color=pixels[pos];tool=0;}return true;}
            save();
            if(tool==2&&b==0){fill(pixels,pos,color);if(mirror)fill(pixels,j*N+N-1-i,color);return true;}
        }else if(last<0)return true;
        int c=tool==1||b==1?0:color;
        if(last!=-1){
            int u=last%N,v=last/N,n=max(abs(i-u),abs(j-v));
            for(int k=1;k<n;k++)put(round(u+(i-u)*k/(float)n)+N*round(v+(j-v)*k/(float)n),c);
        }
        put(pos,c);last=pos;return true;
    }
    boolean key(int key,int flags){
        if((flags&2)!=0&&(key==90||key==89)){undo(key==89||(flags&1)!=0);return true;}
        return false;
    }
    void apply(String data){
        if(!f.held()||!stamp.equals(RoleCard.stamp(f.stack()))){tell("手牌已改變，請重新開啟畫板");return;}
        if(!data.isEmpty()&&Arrays.stream(pixels).allMatch(c->c==0)){tell("請先繪製圖案，或使用還原預設");return;}
        d.emit("paintItem",f.hand,data,stamp,0,0);dirty=false;f.reset();d.go(9);
    }
    void draw(){
        int w=d.width,h=d.bottom;
        cell=max(4,min((h-y0-2)/N,(w-184)/N));
        int size=cell*N,x=x0+size+11,r=w-x-10;
        d.btn("‹ 返回",10,29,53,()->f.key(256,0));
        d.label("外觀畫板 · 16 × 16"+(dirty?"  *":""),69,33,w-177,gold);
        d.btn("套用到手牌",w-99,29,89,sea,true,()->apply(encode(pixels)));
        d.box(x0-1,y0-1,size+2,size+2,0xff475568);
        for(int i=0;i<256;i++){
            int u=i%N,v=i/N,l=x0+u*cell,t=y0+v*cell;
            d.box(l,t,cell-1,cell-1,pixels[i]==0?((u+v)%2==0?0xff182636:0xff223347):pixels[i]);
            if(d.mx>=l&&d.mx<l+cell&&d.my>=t&&d.my<t+cell)d.g.drawBorder(l,t,cell,cell,0xffffdf86);
        }
        int p=min(20,min(r/8,(h-128)/4));p=max(8,p);int y=51;
        for(int k=0;k<32;k++){
            int c=PAL[k],l=x+(k%8)*p,t=y+k/8*p;
            d.box(l,t,p-2,p-2,c);
            if(c==color)d.g.drawBorder(l-1,t-1,p,p,0xffffffff);
            d.hits.add(new Desk.Hit(l,t,p-1,p-1,()->{color=c;tool=0;}));
        }
        if(r>=8*p+42){
            int scale=min(4,min((r-8*p-5)/N,p*4/N)),xx=x+8*p+5;
            d.box(xx,y,scale*N,scale*N,0xff182636);
            for(int i=0;i<256;i++)if(pixels[i]!=0)d.box(xx+(i%N)*scale,y+i/N*scale,scale,scale,pixels[i]);
        }
        y+=4*p+3;
        String[] tools={"鉛筆","橡皮","填色","吸色"};
        for(int j=0;j<4;j++){int k=j;d.btn(tools[k],x+j*(r/4),y,r/4-2,sea,tool==j,()->tool=k);}
        int third=r/3;
        y+=18;d.btn("復原",x,y,third-2,()->undo(false));d.btn("重做",x+third,y,third-2,()->undo(true));
        d.btn("鏡像",x+2*third,y,third-2,gold,mirror,()->mirror=!mirror);
        y+=18;d.btn("清空",x,y,third-2,()->{save();Arrays.fill(pixels,0);});
        d.btn(d.confirm.equals("default")?"確認還原":"還原預設",x+third,y,r-third-2,rose,false,()->{if(d.confirm.equals("default"))apply("");else d.confirm="default";});
        y+=22;if(y+12<h){d.box(x,y,10,10,color);d.label(String.format("#%06X",color&0xffffff)+"  ·  右鍵擦除，中鍵取色",x+14,y+1,r-16,muted);}
        if(y+37<h)d.label("只改手上這張。之後合成的副本會繼承圖案。",x,y+20,r,muted);
        d.input("自訂色碼，例如 #5BCDEA","選取顏色",()->{
            String raw=d.field.getText().strip();if(!raw.matches("#?[a-fA-F0-9]{6}")){tell("請輸入 6 位 RGB 色碼");return;}
            color=0xff000000|Integer.parseInt(raw.replace("#",""),16);tool=0;d.field.setText("");
        });
    }
}
