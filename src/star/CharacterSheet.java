package star;

import java.util.*;
import net.minecraft.text.Text;
import static java.lang.Math.*;
import static star.Table.*;
import static star.Client.*;
import static star.Desk.*;

/** Standalone character sheet. Physical cards never display campaign navigation. */
final class CharacterSheet {
    final Desk d;
    final Creation creation;
    boolean setupHP,blank,editing,ready,dragSwitch;int switchMid;
    int tab,fieldIndex=-1;
    String form="",prompt="",forId="",editName="";
    long editRev;boolean editingSlots,preparing;
    static final String[] TABS={"總覽","物品","特性","法術","效果","傳記","交接"};
    static final int brass=0xffb39b67,light=0xfff3ece2,coal=0xff242327,blood=0xff641a2b;
    int dark,sub,base,panel,row1,red,w,h,x,wide,L;
    Actor a;
    CharacterSheet(Desk d){this.d=d;creation=new Creation(d,this);ready=prefs.onlyReady;}
    int trim(int c){return c|0xff000000;}
    void fill(int x,int y,int w,int h,int c){if(w>0&&h>0)d.box(x,y,w,h,trim(c));}
    boolean over(int x,int y,int w,int h){return d.mx>=x&&d.mx<x+w&&d.my>=y&&d.my<y+h;}
    void hit(int x,int y,int w,int h,Runnable task){d.hits.add(new Desk.Hit(x,y,w,h,task));}
    void print(String s,int x,int y,int max,int color,boolean center){
        var font=mc().textRenderer;
        String str=d.fit(s,max);
        d.g.drawText(font,str,x+(center?(max-font.getWidth(str))/2:0),y,trim(color),false);
        if(!s.equals(str)&&over(x,y-3,max,14))d.hover=s;
    }
    void label(String s,int x,int y,int w,int col){print(s,x,y,w,col,false);}
    void center(String s,int x,int y,int w,int col){print(s,x,y,w,col,true);}
    void key(String s,int x,int y,int w,boolean on,Runnable task){
        boolean hi=over(x,y,w,16);hit(x,y,w,16,task);
        fill(x,y,w,16,hi?0xff8c3946:on?blood:coal);
        fill(x,y+15,w,1,on||hi?0xffe4bf78:0xff867659);
        center(s,x+2,y+4,w-4,hi||on?0xffffdf9a:light);
    }
    void paper(int x,int y,int w,int h){
        fill(x,y,w,h,brass);fill(x+1,y+1,w-2,h-2,panel);
    }
    void palette(){
        w=d.width;h=d.height;a=d.a;
        dark=prefs.darkPaper?0xfff0e8d9:0xff2c2423;sub=prefs.darkPaper?0xffc1b4a5:0xff655246;
        base=prefs.darkPaper?0xff211e25:0xffece4dc;panel=prefs.darkPaper?0xff332f35:0xfffaf5ed;
        row1=prefs.darkPaper?0xff413943:0xffeaddd2;red=prefs.darkPaper?0xffffb89f:0xff711b2f;
    }
    void header(String title,String subtitle){
        fill(0,0,w,h,0xff17141a);fill(5,4,w-10,h-9,base);
        for(int j=0;j<45;j++)fill(5,4+j,w-10,1,0xff45141e+j*0x010000+(j/4)*0x000001);
        for(int j=0;j<44;j++)fill(7+j*2,4+j,36,1,0xff47151e);
        fill(5,49,w-10,2,brass);fill(5,4,2,45,brass);
        int t=w>=420?147:89;
        label("MCVTT    /    "+title,15,12,w-t-22,0xffffeac3);
        label(subtitle,15,29,w-t-22,0xffeed8c2);
        key("×",w-27,9,17,false,d::close);
    }
    void change(int i){
        tab=i;form="";editingSlots=preparing=false;d.confirm="";d.offset=0;d.resetField();d.field.setText("");d.setFocused(null);
    }
    void begin(String op,int index,String tip,String value){
        form=op;prompt=tip;fieldIndex=index;editRev=view.rev;
        editName=op.equals("spellStep")?a.actions.get(index).name:"";
        d.field.setMaxLength(op.equals("cardIntro")?160:op.equals("cardName")?24:240);
        d.field.setText(value);d.focusInput();
    }
    void editInput(){
        if(form.isEmpty())return;
        if(form.equals("search")){fill(5,h-45,w-10,39,coal);d.input("搜尋名稱","清除",()->{d.field.setText("");d.offset=0;});return;}
        fill(5,h-45,w-10,39,coal);
        label(prompt,11,h-41,w-25,light);
        d.input(prompt,"儲存",()->{
            String value=d.field.getText().strip();
            if(form.equals("cardName")&&value.isBlank()){tell("請填入角色名稱");return;}
            if((form.equals("spellStep")||form.equals("slotEdit"))&&view.rev!=editRev){
                form="";d.field.setText("");d.setFocused(null);tell("戰局已變更，請重新選擇欄位");return;
            }
            d.emit(form,fieldIndex,value,editName,0,0);
            form="";d.field.setMaxLength(240);d.field.setText("");d.setFocused(null);
        });
    }
    boolean inPlace(){return form.equals("inline")||form.equals("nameHere");}
    void point(String key,int index,String value,int xx,int yy,int ww){
        editRev=view.rev;form=key.equals("name")?"nameHere":"inline";editName=key;fieldIndex=index;
        int size=min(w-26,max(43,ww));
        d.field.setWidth(size);d.field.setHeight(17);d.field.setX(max(10,min(w-size-9,xx)));d.field.setY(yy);
        d.field.setMaxLength(key.equals("training")?120:key.equals("bio")?160:key.equals("name")?24:12);
        d.field.setText(value);d.focusInput();d.field.setSelectionStart(0);d.field.setSelectionEnd(value.length());
    }
    void here(){
        d.hint=editName.equals("max")?"HP 上限   ·   Enter 儲存   ·   Esc 取消":"Enter 儲存   ·   Esc 取消   ·   速度單位為呎";
        d.field.setPlaceholder(net.minecraft.text.Text.literal(""));
        d.enter=()->{
            if(view.rev!=editRev){tell("資料已更新，請重新編輯");change(tab);return;}
            String val=d.field.getText().strip();
            try{
                if(form.equals("nameHere"))d.emit("cardName",0,clean(val,24),"",0,0);
                else{
                    Adventure.edit(G.fromJson(G.toJson(a),Actor.class),editName,fieldIndex,val,view.gm);
                    d.emit("inline",fieldIndex,val,editName,0,0);
                }
                form="";d.resetField();d.field.setText("");d.setFocused(null);
            }catch(Exception e){tell(e.getClass()==IllegalArgumentException.class?e.getMessage():"請檢查數值");}
        };
        key("儲存",w-41,185,35,true,d.enter);
    }
    final Actor empty=Adventure.blank("","");
    void backBlank(){
        if(tab==-1)tab=-2;
        else{tab=0;d.focusInput();}
        d.offset=0;
    }
    void blankPage(){
        a=empty;
        int area=min(372,w-32),left=(w-area)/2,top=59+max(0,(h-240)/2);
        header("空白角色卡",tab<0?"其他建角方式":"先取名字，其他資料可以稍後再填");
        if(tab==-1){
            var list=view.actors.stream().filter(b->view.can(b)&&!view.obscured(b)).toList();
            key("‹ 返回",12,58,48,false,this::backBlank);
            label(list.isEmpty()?"尚無可綁定的角色":"點角色，把空白卡綁定到原角色",65,62,w-80,red);
            int per=max(1,(h-123)/18),last=d.limit(per,list.size());
            for(int i=d.offset;i<last;i++){
                Actor b=list.get(i);
                key(b.title(),12,79+(i-d.offset)*18,w-24,false,()->{d.choose(b);d.emit("cardLink",d.folio.hand,"","",0,0);});
            }
            if(list.size()>per)d.pager(12,h-39,w-24,per,list.size());
            d.hint="綁定後，多張卡片會同步同一名角色。";return;
        }
        if(tab==-2){
            key("‹ 回到命名",left,top,82,false,this::backBlank);
            String[] labels={"5etools","匯入 FVTT","讀取草稿","綁定舊角色","繪製角卡"};
            String[] tips={"從書庫逐步選職業、物品與法術","載入匯出的角色資料","繼續上次儲存的本機建角草稿","讓這張卡同步既有的角色","設計這張實體卡片的圖案"};
            Runnable[] actions={()->creation.open(0),()->d.go(4),creation::load,()->{tab=-1;d.offset=0;},d.folio.paint::start};
            for(int i=0;i<labels.length;i++){
                int yy=top+25+i*25;
                key(labels[i],left,yy,86,false,actions[i]);
                label(tips[i],left+94,yy+4,area-94,dark);
            }
            d.hint="也可以先命名，之後再從書庫加入項目。";return;
        }
        paper(left,top,area,62);
        d.g.drawItem(d.folio.stack(),left+10,top+9);
        label("角色姓名",left+33,top+13,area-45,red);
        d.field.setMaxLength(24);d.field.setX(left+11);d.field.setY(top+33);
        d.field.setWidth(area-101);d.field.setHeight(18);
        d.field.setPlaceholder(Text.literal("輸入名字，按 Enter"));
        d.enter=()->{
            String name=d.field.getText().strip();
            if(name.isBlank()){tell("請先為角色命名");d.focusInput();return;}
            d.emit("cardCreate",d.folio.hand,name,"",0,0);
        };
        key("建立角色",left+area-83,top+34,72,true,d.enter);
        for(int i=0;i<6;i++){
            int xx=left+i*area/6,cell=left+(i+1)*area/6-xx;
            fill(xx,top+71,cell-1,31,panel);
            center(AB[i],xx,top+76,cell,sub);
            center("10",xx,top+89,cell,dark);
        }
        label("初始能力皆為 10，開卡後點「編輯」即可修改。",left,top+111,area,sub);
        key("更多建角方式",left,top+134,97,false,()->{
            d.resetField();d.setFocused(null);tab=-2;d.offset=0;
        });
        label("匯入、讀草稿或綁定舊角色",left+104,top+138,area-104,sub);
        d.hint="名字最多 24 字，建立後點「扮演角色」。";
    }
    void draw(){
        palette();d.folio.inspect();
        if(d.page==13){creation.draw();return;}
        if(blank&&d.folio.held()&&a!=null&&RoleCard.link(d.folio.stack()).equals(a.id)){blank=false;change(0);}
        if(blank){blankPage();return;}
        if(a==null||view.obscured(a)||!d.folio.missing.isEmpty()){
            header("角色卡","未綁定或此角色目前不可見");
            if(d.folio.held()&&!d.folio.missing.isEmpty())key("解除失效連結",14,72,120,false,()->{d.emit("cardClear",d.folio.hand,"",d.folio.missing,0,0);d.close();});
            else key("逐步建角",14,72,120,true,()->creation.open(0));
            return;
        }
        if(!a.id.equals(forId)){forId=a.id;change(0);editing=false;}
        boolean own=view.can(a);
        String lore=own&&!a.bio.isBlank()?a.bio:SIZES[a.stature+2]+"   ·   "+view.players.getOrDefault(a.owner,"DM");
        if(own&&!editing&&!a.profession.isEmpty())lore=Profession.describe(a)+"   ·   "+lore;
        header(a.title(),lore);
        if(editing&&own){
            hit(10,6,w-171,18,()->point("name",0,a.name,10,6,w-178));
            hit(10,26,w-171,16,()->point("bio",0,a.bio,10,26,w-178));
        }
        boolean active=a.id.equals(view.playing.get(view.me));
        if(own){
            int size=w>=420?59:37;
            int start=w-33-size;switchMid=start+size/2;
            fill(start,9,size,16,editing?0xff967949:coal);
            fill(editing?start+size-14:start+2,11,12,12,editing?0xffffe5a0:0xffb4aa9a);
            center(editing?"完成":"編輯",start+(editing?1:14),13,size-15,light);
            hit(start,9,size,16,()->{dragSwitch=true;editing=!editing;change(0);});
            if(w>=420&&!a.npc)key(active?"恢復本人":"扮演",w-96-size,9,60,active,()->play(active));
            if(!a.npc)key("職業 Lv."+a.level,w-92,27,82,true,()->mc().setScreen(new ProfessionScreen(d,a)));
            else{
                label("LV "+a.level,w-65,31,50,0xffffd986);
                if(editing)hit(w-65,27,50,16,()->point("level",0,""+a.level,w-65,27,50));
            }
            if(w>=420)key(prefs.darkPaper?"淺色":"深色",w-154,27,57,false,()->{prefs.darkPaper=!prefs.darkPaper;savePrefs();});
        }
        L=max(89,min(170,(w-46)*28/100));x=L+15;wide=w-x-46;
        int end=h-(form.isEmpty()||inPlace()?22:48);
        fill(10,55,L,end-55,coal);fill(10,55,L,1,brass);
        int pic=max(29,min(min(L-10,96),end-164));
        var tex=a.portrait.isEmpty()||!prefs.portraits?null:CardArt.portrait(a);
        int pw=tex!=null?pic*3/4:pic,px=10+(L-pw)/2;
        fill(px-2,60,pw+4,pic+4,brass);fill(px-1,61,pw+2,pic+2,coal);
        if(tex!=null)CardArt.show(d.g,tex,px,62,pw,pic);
        else{
            var skin=textures.get(a.skin);
            if(skin==null&&a.npc&&MonsterStyle.outfit(MonsterStyle.form(a.name)))skin=MonsterView.costume(MonsterStyle.form(a.name));
            if(skin==null&&mc().world!=null)for(var p:mc().world.getPlayers())if(p.getUuidAsString().equals(a.owner))skin=p.getSkinTextures().texture();
            if(skin!=null)d.dFace(skin,px,62,pic);
            else {d.g.drawItem(d.folio.stack(),px+pw/2-8,62+pic/2-8);}
        }
        hit(px,62,pw,pic,()->{d.folio.side=a.layout;d.go(10);});
        if(over(px,62,pw,pic))d.hover="檢視或上傳立繪";
        int y=66+pic;
        center("AC "+a.ac+"   "+a.speed*5+" 呎",13,y,L-6,0xfff5dcac);
        fill(15,y+13,L-10,14,0xff503034);fill(15,y+13,(L-10)*a.hp/max(1,a.max),14,0xff336146);
        center("HP "+a.hp+"/"+a.max+(a.temp>0?" +"+a.temp:""),15,y+16,L-10,light);
        if(own){
            if(editing){
                hit(12,y-3,L/2,15,()->point("ac",0,""+a.ac,12,y-3,L/2));
                hit(12+L/2,y-3,L/2,15,()->point("speed",0,""+a.speed*5,12+L/2,y-3,L/2));
                int unit=(L-8)/3;
                for(int i=0;i<3;i++){
                    int k=i,xx=14+i*unit;String field=new String[]{"hp","max","temp"}[k];
                    int value=new int[]{a.hp,a.max,a.temp}[k];
                    fill(xx,y+13,unit-1,14,k==2?blood:0xff315241);
                    center((k==2?"+":"")+value,xx,y+16,unit-1,light);
                    hit(xx,y+13,unit,14,()->point(field,0,""+value,xx,y+12,unit));
                    if(over(xx,y+13,unit,14))d.hover=new String[]{"目前 HP","HP 上限","暫時 HP"}[k];
                }
            }else if(!a.npc&&a.max==0&&!view.order.contains(a.id)){
                if(setupHP){setupHP=false;point("max",0,"",15,y+12,L-10);}
                if(!inPlace())key("設定 HP 上限",13,y+12,L-6,true,()->point("max",0,"",15,y+12,L-10));
            }else if(view.gm)hit(15,y+13,L-10,14,()->begin("hp",0,"治療填正數，扣血填負數",""));
            int yy=y+33;
            if(yy+14<end-37)center("熟練 "+(a.level>0?sign(2+(a.level-1)/4):"—")+"   "+SIZES[a.stature+2],12,yy,L-4,light);
            if(yy+30<end-37){
                center("★  最愛",12,yy+16,L-4,0xffffd584);
                int fy=yy+30;
                for(int j=0;j<a.actions.size()&&fy+16<=end-38;j++)if(pinned(j)){
                    int k=j;key(a.actions.get(j).name,14,fy,L-8,false,()->use(k));fy+=17;
                }
            }
            if(end-y>=65){
                key("Skin",13,end-36,(L-8)/2,false,d.folio.look::open);
                key("立繪",15+(L-8)/2,end-36,(L-8)/2,false,()->{d.folio.side=a.layout;d.go(10);});
            }
            if(end-y>=46&&editing)key("繪製角卡",13,end-18,L-6,true,d.folio.paint::start);
            else if(end-y>=46&&bound()&&Summons.controls(a,view.me,view.gm)){
                if(a.body.isEmpty()&&!view.order.contains(a.id))key("召喚至準星",13,end-18,L-6,true,()->{d.doIt("summon",d.folio.hand);d.close();});
                else key("指揮怪物",13,end-18,L-6,true,()->QuickActions.open(a));
            }
            else if(end-y>=46&&a.npc)key("領怪物卡",13,end-18,L-6,true,()->d.doIt("cardPrint"));
            else if(end-y>=46)key(active?"恢復本人":"扮演角色",13,end-18,L-6,true,()->play(active));
        }
        if(!own){
            int right=w-x-10;label("公開介紹",x,73,right,red);paragraph(a.intro,x,93,right,end-32);
            if(!a.npc&&bound())key(a.requester.equals(view.me)?"撤回申請":"申請接手",x,end-22,right,false,()->d.doIt(a.requester.equals(view.me)?"cardWithdraw":"cardAsk",d.folio.hand));return;
        }
        for(int i=0;i<TABS.length;i++){
            int k=i;key(TABS[i],w-41,56+i*18,35,tab==i,()->change(k));
        }
        int cell=wide/6;
        for(int i=0;i<6;i++){
            int k=i,xx=x+i*cell;
            paper(xx,44,cell-2,33);
            center(AB[k],xx,47,cell-2,sub);
            center(sign(a.mod[k]),xx,58,cell-2,red);
            fill(xx+4,69,cell-10,12,coal);center(a.scores[k]>0?""+a.scores[k]:"—",xx+4,71,cell-10,light);
            hit(xx,44,cell-2,38,()->{
                if(editing)point("score",k,""+a.scores[k],xx,65,cell-2);
                else d.doIt("check",24+k);
            });
        }
        if(tab==0)summary(end);
        else if(tab==3&&editingSlots)slotPage();
        else if(tab==3&&preparing)preparePage(end);
        else if(tab<=3)actions(end);
        else if(tab==4)effects(end);
        else if(tab==5)biography(end);
        else trade(end);
        if(inPlace())here();else editInput();
    }
    boolean bound(){return d.folio.held()&&RoleCard.link(d.folio.stack()).equals(a.id);}
    void play(boolean active){
        if(active)d.doIt("unplay");
        else if(bound())d.doIt("play",d.folio.hand);
        else d.doIt("playPack");
    }
    void paragraph(String s,int x,int y,int w,int end){
        for(var t:mc().textRenderer.wrapLines(Text.literal(s),w)){
            if(y+11>end){d.hover=s;return;}d.g.drawText(mc().textRenderer,t,x,y,dark,false);y+=12;
        }
    }
    void summary(int end){
        int left=wide/2,right=x+left+3,rw=wide-left-3;
        int count=max(1,(end-123)/14);
        if(end>=358)count=18;
        int last=d.limit(count,18);
        paper(x,87,left,end-87);center("技能",x,92,left,red);
        for(int j=d.offset;j<last;j++){
            int k=j,y=105+(j-d.offset)*14;
            if(over(x,y,left,14)||j%2==0)fill(x+1,y,left-2,14,row1);
            label((a.skills[k]>a.mod[ATTR[k]]?"● ":"○ ")+SK[k],x+4,y+3,left-28,dark);
            center(sign(a.skills[k]),x+left-25,y+3,24,red);hit(x,y,left,14,()->{if(editing)point("skill",k,""+a.skills[k],x,y,left);else d.doIt("check",k);});
        }
        if(count<18)page(x,end-17,left,count,18);
        paper(right,87,rw,66);center("豁免",right,92,rw,red);
        for(int j=0;j<6;j++){
            int k=j,xx=right+2+j%2*((rw-4)/2),y=105+15*(j/2);
            if(over(xx,y,(rw-4)/2,14))fill(xx,y,(rw-4)/2,14,row1);
            center((rw<105?AB[k].substring(0,1):AB[k])+sign(a.saves[k]),xx,y+3,(rw-4)/2,dark);
            hit(xx,y,(rw-4)/2,14,()->{if(editing)point("save",k,""+a.saves[k],xx,y,(rw-4)/2);else d.doIt("check",18+k);});
        }
        String[] rows={"步 "+a.speed*5+"   飛 "+a.fly*5,"泳 "+a.swim*5+"   攀 "+a.climb*5,"掘 "+a.burrow*5+"   察 "+(10+a.skills[12]),
            "熟練 "+(a.training.isBlank()?"—":a.training),"抗性 "+a.res,"免疫 "+a.immune,"易傷 "+a.weak,
            "施法 "+(a.casting<0?"未設":AB[a.casting]),"先攻 "+sign(a.mod[1])};
        int per=max(1,(end-175)/15);
        if(infoOff>=rows.length||per>=rows.length)infoOff=0;
        for(int j=infoOff;j<min(rows.length,infoOff+per);j++){
            int k=j,yy=155+(j-infoOff)*15;
            fill(right,yy,rw,14,j%2==0?row1:panel);
            if(k<3){
                String[] values=rows[k].split("   ");
                for(int side=0;side<2;side++)label(values[side],right+3+side*(rw/2),yy+3,rw/2-4,dark);
            }else label(rows[k],right+3,yy+3,rw-5,dark);
            if(j<3&&editing){
                for(int i=0;i<2&&j*2+i<5;i++){
                    int n=j*2+i,xx=right+i*rw/2;
                    hit(xx,yy,rw/2,14,()->point(new String[]{"speed","fly","swim","climb","burrow"}[n],0,""+5*new int[]{a.speed,a.fly,a.swim,a.climb,a.burrow}[n],xx,yy,rw/2));
                }
            }else if(j==3&&editing)hit(right,yy,rw,14,()->point("training",0,a.training,right,yy,rw));
            else if(j>=4&&j<=6)hit(right,yy,rw,14,()->change(4));
            else if(j==7&&editing)hit(right,yy,rw,14,()->d.emit("inline",0,""+((a.casting+2)%7-1),"casting",0,0));
            else if(j==8)hit(right,yy,rw,14,()->{
                if(!view.order.isEmpty()){tell("先攻已開始");return;}
                if(a.enrolled){tell("已登記先攻");return;}
                if(!a.npc&&a.max==0){change(0);editing=false;setupHP=true;return;}
                String reason=QuickActions.blocked(a);
                if(!reason.isEmpty()){tell(reason+"，請先扮演有 HP 的角色或召喚怪物");return;}
                d.doIt("enroll");
            });
        }
        if(per<rows.length)key("更多資料 ›",right,end-17,rw,false,()->infoOff=infoOff+per>=rows.length?0:infoOff+per);
    }
    int infoOff;
    void page(int x,int y,int w,int per,int size){
        key("‹",x,y,18,false,()->d.offset=max(0,d.offset-per));
        center((d.offset+1)+"–"+min(d.offset+per,size)+"/"+size,x+18,y+4,w-36,sub);
        key("›",x+w-18,y,18,false,()->{if(d.offset+per<size)d.offset+=per;});
    }
    String pin(int i){return QuickActions.pin(a,i);}
    boolean pinned(int i){return prefs.pins!=null&&prefs.pins.contains(pin(i));}
    void use(int i){useAction(a,i);}
    static void useAction(Actor a,int i){
        if(view.order.contains(a.id)){
            if(!a.conscious()||!view.turn.equals(a.id)&&a.actions.get(i).cost!=2){tell("尚未輪到你，或角色無法行動");return;}
            if(a.spent(a.actions.get(i).cost)){tell("本回合已用過這類動作");return;}
        }
        if(view.busy){tell("請先完成本次結算");return;}
        var f=a.actions.get(i);
        if(f.unprepared()){tell("此法術尚未準備，請到法術頁按準備");return;}
        if(!Casting.ready(a,f)){tell("次數或法術位不足，戰鬥外可按 B → 長休");return;}
        if(!a.npc&&Summons.recognizes(f)){mc().setScreen(new SummonScreen(mc().currentScreen,a,i));return;}
        var pos=near.spots().get(a.id);
        if(pos==null){tell(a.npc?"請先用怪物卡 Shift＋右鍵召喚":"請先按「扮演角色」");return;}
        if(f.shape==5)RollDialog.cast(a.id,i,pos,List.of(a.id));
        else{aim=new Aim(a,i,0,Casting.first(a,f));mc().setScreen(null);}
    }
    void slotPage(){
        key("‹ 回法術",x,87,58,false,()->change(3));
        boolean editable=editing||view.gm;
        label(editable?"點選各環調整剩餘與上限":"各環剩餘／上限",x+62,91,wide-62,red);
        int unit=wide/3;
        for(int i=0;i<9;i++){
            int k=i+1;
            key(k+"環 "+a.slots[k]+"/"+a.cap[k],x+(i%3)*unit,107+(i/3)*19,unit-2,a.slots[k]>0,
                ()->{if(editable)point("slot",k,a.slots[k]+" "+a.cap[k],x+(k-1)%3*unit,107+(k-1)/3*19,unit-2);else tell("開啟角卡編輯後，可在調環位手填剩餘與上限");});
        }
        if(form.isEmpty())paragraph(editable?"例如填 1 3，表示剩 1 格、上限 3 格。修改上限會切換成手填。":"選「職業 Lv」可依等級自動計算。開啟編輯可手動調整。",x,169,wide,h-22);
    }
    void preparePage(int end){
        key("‹ 法術",x,87,43,false,()->change(3));
        String term=d.field.getText().strip().toLowerCase(Locale.ROOT);
        var ids=new ArrayList<Integer>();int count=0,total=0,fixed=0;
        for(int i=0;i<a.actions.size();i++){
            Action f=a.actions.get(i);if(!f.preparable())continue;
            if(f.fixed())fixed++;else{total++;if(!f.unprepared())count++;}
            if(f.name.toLowerCase(Locale.ROOT).contains(term))ids.add(i);
        }
        label("已備 "+count+"/"+total+" · 常備 "+fixed,x+47,91,wide-47,red);
        ids.sort(Comparator.comparingInt(i->a.actions.get(i).slot));
        int top=107,per=max(1,(end-top-18)/19),last=d.limit(per,ids.size());
        if(ids.isEmpty())label("沒有符合的有環法術",x,top+4,wide,sub);
        for(int j=d.offset;j<last;j++){
            int i=ids.get(j),y=top+(j-d.offset)*19;Action f=a.actions.get(i);
            key(f.fixed()?"常備":f.unprepared()?"未備":"已備",x,y,37,!f.unprepared(),()->{
                if(f.fixed()){tell("此法術始終準備");return;}
                if(view.busy){tell("請先完成本次結算");return;}
                if(!view.gm&&view.order.contains(a.id)){tell("先攻期間請由主持人調整");return;}
                d.emit("prepareSpell",i,f.unprepared()?"on":"off",f.name,0,0);
            });
            label(f.slot+"環  "+f.name+(f.focus?" · 專注":""),x+42,y+4,wide-42,f.unprepared()?sub:dark);
        }
        if(ids.size()>per)page(x,end-17,wide,per,ids.size());
    }
    void actions(int end){
        String type=new String[]{"","gear","feature","spell"}[tab];
        key("＋",x,87,18,true,()->d.custom(-1,tab));
        key("5etools",x+20,87,48,true,()->creation.addToExisting(tab));
        key(ready?"可用":"全部",x+70,87,42,ready,()->{ready=!ready;d.offset=0;});
        int start=114;
        if(tab==3){
            key("準備",x+114,87,37,false,()->{change(3);preparing=true;form="search";d.focusInput();});
            start+=39;
        }
        if(wide-start>=28)key("搜尋",x+start,87,wide-start,false,()->{form=form.equals("search")?"":"search";d.field.setText("");d.offset=0;if(!form.isEmpty())d.focusInput();});
        int top=107;
        if(tab==3&&end>=190){
            String slots="";for(int j=1;j<=9;j++)if(a.cap[j]>0)slots+=j+"環 "+a.slots[j]+"/"+a.cap[j]+"   ";
            key(view.gm||editing?"調環位":"法術位",x,106,49,false,()->{change(3);editingSlots=true;});
            int pad=52;
            if(view.can(a)&&(!a.npc||view.gm)){key("長休",x+pad,106,36,false,()->QuickActions.rest(d,a));pad+=38;}
            label(editing?"點項目編輯":slots.isEmpty()?"尚無法術位":slots,x+pad,110,wide-pad,red);top+=18;
        }
        var ids=new ArrayList<Integer>();
        String term=form.equals("search")?d.field.getText().toLowerCase(Locale.ROOT):"";
        for(int i=0;i<a.actions.size();i++){
            var f=a.actions.get(i);
            if(!CharBuilder.section(f).equals(type)||!f.name.toLowerCase(Locale.ROOT).contains(term))continue;
            if(ready&&(!Casting.ready(a,f)))continue;ids.add(i);
        }
        if(tab==3)ids.sort(Comparator.comparingInt(i->a.actions.get(i).slot));
        int per=max(1,(end-top-18)/19),last=d.limit(per,ids.size());
        if(ids.isEmpty())label("目前無項目",x,top+7,wide,sub);
        for(int j=d.offset;j<last;j++){
            int i=ids.get(j),y=top+19*(j-d.offset);
            var f=a.actions.get(i);boolean hover=over(x+20,y,wide-20,18);
            fill(x,y,wide,18,hover?0xff894156:j%2==0?panel:row1);
            center(pinned(i)?"★":"☆",x,y+5,18,red);
            hit(x,y,19,18,()->{if(prefs.pins==null)prefs.pins=new LinkedHashSet<>();if(!prefs.pins.remove(pin(i)))prefs.pins.add(pin(i));savePrefs();});
            int txt=wide>196?78:0;
            label((f.unprepared()?"未備 ":f.fixed()?"常備 ":"")+(tab==3?(f.slot==0?(f.note.startsWith("費用與效果另判")?"另判  ":"戲法  "):f.slot+"環"+(Casting.first(a,f)>f.slot?"↑"+Casting.first(a,f):"")+"  "):"")+f.name+(f.uses>=0?" ×"+f.left:""),x+21,y+5,wide-24-txt,hover?light:dark);
            if(txt>0)center(f.kind==5?"敘事":f.dice+(f.kind==1||f.kind==2?" DC"+f.dc:""),x+wide-txt,y+5,txt-2,hover?light:red);
            if(hover)d.hover=f.label()+" · "+COSTS[f.cost]+" · "+d.actionInfo(f)+(f.kind!=5?" "+f.note:"");
            hit(x+20,y,wide-20,18,()->{
                if(editing)d.custom(i,tab);else use(i);
            });
        }
        if(ids.size()>per)page(x,end-17,wide,per,ids.size());
    }
    void effects(int end){
        if(editing){
            label("點擊循環  ·  抗性 → 免疫 → 易傷 → 無",x,90,wide,red);
            int c=wide/3;
            for(int j=0;j<TYPES.length;j++){
                int k=j;String t=TYPES[k],mark=a.res.contains(t)?"抗":a.immune.contains(t)?"免":a.weak.contains(t)?"弱":"";
                key(t+" "+mark,x+j%3*c,106+j/3*18,c-2,!mark.isEmpty(),()->d.emit("inline",k,"","res",0,0));
            }return;
        }
        label("狀態  "+a.statusText(),x,90,wide,red);
        int col=wide/3;
        for(int j=0;j<STATES.length;j++){
            int i=j;if(i==5||i==6)continue;key(STATES[i],x+j%3*col,106+j/3*18,col-2,a.has(STATES[i]),()->{if(view.gm)d.doIt("status",i);else tell("狀態由 DM 調整");});
        }
        if(a.has("專注")&&view.can(a)){
            key(d.confirm.equals("dropFocus")?"再按確認":"結束專注",x+col*2,142,col-2,true,()->{
                if(d.confirm.equals("dropFocus")){d.doIt("dropFocus");d.confirm="";}
                else d.confirm="dropFocus";
            });
            label("專注中 · "+a.focusName(),x,164,wide,red);
        }else if(d.confirm.equals("dropFocus"))d.confirm="";
        paragraph("抗性 "+a.res+"   免疫 "+a.immune+"   易傷 "+a.weak,x,a.has("專注")?179:166,wide,end-20);
        if(view.can(a)&&(!a.npc||view.gm)&&end>191)key("長休",x,end-17,wide,false,()->QuickActions.rest(d,a));
    }
    void biography(int end){
        key("編輯介紹",x,89,wide/2-1,false,()->begin("cardIntro",0,"公開介紹（最多 160 字）",a.intro));
        key("分享至場內",x+wide/2,89,wide/2,false,()->d.doIt("cardShare"));
        paragraph(a.bio+"  "+a.intro,x,113,wide,end);
    }
    void trade(int end){
        var f=d.folio;int hand=f.hand;
        if(!a.requester.isEmpty()){
            String id=a.requester;
            label(view.players.getOrDefault(id,"離線")+" 申請接手",x,91,wide,red);
            key("退回",x,108,wide/2-1,false,()->d.emit("cardDecline",0,"",id,0,0));
            key(d.confirm.equals(id)?"確認交付":"同意接手",x+wide/2,108,wide/2,true,()->{if(d.confirm.equals(id))d.emit("cardAccept",0,"",id,0,0);else d.confirm=id;});return;
        }
        if(bound()){
            key(d.confirm.equals("clear")?"再按解除綁定":"解除綁定",x,89,wide,false,()->{
                if(d.confirm.equals("clear")){d.emit("cardClear",hand,"",a.id,0,0);d.close();}else d.confirm="clear";});
            if(view.gm)key("另存角色並改綁手牌",x,108,wide,false,()->begin("cardFork",hand,"新角色名稱",""));
        }else if(f.held())key("綁定手牌",x,89,wide,false,()->{String id=RoleCard.link(f.stack());if(!id.isBlank()&&!d.confirm.equals(id)){d.confirm=id;tell("再次點擊將取代原綁定");return;}d.emit("cardLink",hand,"",id,0,0);});
        else key("領此角卡",x,89,wide,false,()->d.doIt("cardPrint"));
        key("繪製物品外觀",x,127,wide,true,d.folio.paint::start);
        paragraph("把角卡交給玩家，由對方右鍵申請接手。複製物品不會自動取得角色控制權。",x,151,wide,end);
    }
}
