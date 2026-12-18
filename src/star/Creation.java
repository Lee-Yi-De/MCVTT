package star;

import java.util.*;
import java.nio.file.*;
import net.minecraft.text.Text;
import static star.CharacterSheet.*;
import static star.Table.*;
import static star.SourceBook.*;
import static star.Client.*;
import static java.lang.Math.*;

/** Character creation and a focused picker for an existing sheet. */
final class Creation {
    final Desk d;
    final CharacterSheet s;
    static final String[] STEP={"姓名與能力","職業","子職","種族","背景","技能熟練","專長","職業特性","物品","法術","核對"};
    static final int[] PART={-1,1,1,2,3,-1,4,1,5,0,-1};
    static final String[] KEYS={"","class","subclass","race","background","","feat","classFeature","item","spell",""};
    int step,from,oldOff,edition,ring=-1;
    boolean add,editing,more;
    String last="",target="";
    SourceBook prev;List<Row> list=List.of();
    Row row;String desc="";
    Creation(Desk d,CharacterSheet sheet){this.d=d;s=sheet;}
    CharBuilder draft(){return d.shelf.draft;}
    Path file(){return catalogFile().resolveSibling("draft-"+mc().player.getUuidAsString()+".json");}
    void save(){
        try{
            String json=G.toJson(draft());check(json.length()<=2000000,"草稿過大");
            Storage.replace(file(),json);tell("已儲存本機草稿 · "+draft().name);
        }catch(Exception ex){tell("草稿未儲存，請確認磁碟空間或減少項目");}
    }
    void load(){
        try{
            if(!Files.exists(file())){tell("還沒有本機草稿");return;}
            check(Files.size(file())<8000000,"草稿過大");
            var pc=G.fromJson(Files.readString(file()),CharBuilder.class);
            pc.build();check(pc.level>=1&&pc.level<=20&&pc.casting>=-1&&pc.casting<6,"角卡資料不完整");
            d.shelf.draft=pc;open(0);tell("已讀取 "+pc.name+" 的草稿");
        }catch(Exception|StackOverflowError e){tell("無法讀取草稿");}
    }
    void enter(int i){
        step=i;last="";prev=null;row=null;more=false;d.offset=0;editing=false;d.confirm="";
        d.field.setMaxLength(120);d.field.setText("");d.setFocused(null);
    }
    void open(int i){
        d.sheetMode=true;add=false;d.go(13);enter(i);
        if(Bookshelf.book==null&&!Bookshelf.busy)d.shelf.run(null);
    }
    void addToExisting(int tab){
        open(tab==1?8:tab==2?6:9);target=d.a.id;add=true;from=tab;
    }
    void back(){
        if(row!=null){row=null;d.offset=oldOff;return;}
        if(editing){editing=false;d.field.setText("");return;}
        if(add){d.go(9);s.change(from);}
        else if(step>0)enter(step-1);else d.go(9);
    }
    void draw(){
        if(add&&(d.a==null||!target.equals(d.a.id)||!view.can(d.a))){d.go(9);return;}
        var pc=draft();int w=d.width,h=d.height;
        s.header(add?"匯入至 "+d.a.name:"建立角色   ·   "+pc.name,add?"5etools    /    "+STEP[step]:"CHARACTER BUILDER    /    "+(step+1)+"  ·  "+STEP[step]);
        if(!add)s.key("存草稿",w-90,9,55,true,this::save);
        int L=max(76,min(114,w/5)),x=L+15,W=w-x-12;
        int bottom=h-49;
        s.fill(8,52,L-3,bottom-52,coal);
        int n=add?3:STEP.length,dy=min(21,(bottom-55)/n);
        for(int i=0;i<n;i++){
            int k=add?new int[]{6,8,9}[i]:i;
            int y=55+i*dy;
            boolean active=step==k;
            if(active||s.over(9,y,L-4,dy))s.fill(9,y,L-5,dy-1,active?blood:0xff43393a);
            if(active)s.fill(9,y,2,dy-1,brass);
            String lead=add?"＋ ":((i+1<10?"0":"")+(i+1)+"  ");
            s.label(lead+STEP[k],15,y+max(0,(dy-9)/2),L-12,active?0xffffda93:light);
            s.hit(9,y,L-5,dy,()->enter(k));
        }
        if(add&&d.a.level==0)s.paragraph("舊卡未記錄等級。請核對 DC 與命中。",x,53,W,64);
        s.fill(5,h-46,w-10,41,coal);
        if(row!=null)detail(x,add?68:56,W,bottom);
        else if(step==0)stats(x,W,bottom);
        else if(step==5)skills(x,W,bottom);
        else if(step==10)review(x,W,bottom);
        else browse(x,add?68:56,W,bottom);
        if(row!=null)return;
        if(editing){
            d.input("角色名稱","確定",()->{
                try{pc.name=clean(d.field.getText(),24);editing=false;d.field.setText("");d.setFocused(null);}
                catch(Exception e){tell("角色名稱請填 1 到 24 字");}
            });return;
        }
        if(PART[step]>=0){
            d.input("輸入名稱或來源篩選","搜尋",()->d.offset=0);
            d.field.setWidth(max(80,w-247));
            s.key(add?"回角卡":"上一步",w-228,h-24,62,false,this::back);
            if(!add)s.key("下一步 ›",w-162,h-24,72,true,()->enter(step+1));
            else s.key("清空搜尋",w-162,h-24,72,false,()->d.field.setText(""));
        }else{
            s.key("‹ 返回",11,h-24,66,false,this::back);
            if(step==10)s.key("完整預覽與送審",w-127,h-24,114,true,this::preview);
            else s.key("下一步 ›",w-95,h-24,82,true,()->enter(step+1));
            s.center("已選 "+pc.choices.size()+" 項   /   Lv."+pc.level,80,h-20,w-211,light);
        }
    }
    void stats(int x,int W,int bottom){
        var b=draft();
        int c=W/3;
        s.key("姓名  "+b.name,x,57,c-1,true,()->{editing=true;d.field.setText(b.name);d.field.setMaxLength(24);d.focusInput();});
        s.key("−",x+c,57,18,false,()->{b.level=max(1,b.level-1);b.prune();});
        s.center("Lv."+b.level,x+c+18,61,c-37,s.dark);
        s.key("+",x+c*2-19,57,18,false,()->b.level=min(20,b.level+1));
        s.key("施法 "+AB[b.ability()],x+2*c,57,c,false,()->b.casting=(b.ability()+1)%6);
        for(int i=0;i<6;i++){
            int k=i,xx=x+i%3*c,y=79+36*(i/3);
            s.paper(xx,y,c-2,34);
            int mod=b.base==null?floorDiv(b.scores[i]-10,2):b.base.mod[i];
            s.center(AB[i]+" "+sign(mod),xx,y+3,c-2,s.red);
            if(b.base==null){
                s.key("−",xx+2,y+16,17,false,()->b.scores[k]=max(1,b.scores[k]-1));
                s.center(""+b.scores[i],xx+20,y+20,c-42,s.dark);
                s.key("+",xx+c-21,y+16,17,false,()->b.scores[k]=min(30,b.scores[k]+1));
            }else s.center("底卡保留",xx,y+18,c-2,s.sub);
        }
        if(bottom>168){
            s.key("標準陣列",x,152,c-2,false,()->{if(b.base==null)b.scores=new int[]{15,14,13,12,10,8};else tell("底卡保留原始數值");});
            s.key("讀取草稿",x+c,152,c-2,false,this::load);
            s.key(d.confirm.equals("resetDraft")?"確認重設":"重設",x+2*c,152,c-2,false,()->{if(!d.confirm.equals("resetDraft")){d.confirm="resetDraft";return;}d.shelf.draft=new CharBuilder();enter(0);});
        }
        if(bottom>=198)s.paragraph("選職業後自動計算 HP、熟練、豁免及可讀取的法術位。直接點左側可跳步。請在離開前存草稿。",x,175,W,bottom);
        if(bottom>230)s.key("匯入本機 FVTT 角色",x,210,W,false,()->{d.go(4);tell("拖入角色 JSON，選擇預覽 → 以此卡組建");});
    }
    void skills(int x,int W,int bottom){
        var b=draft();int cols=3,c=W/cols;
        int dy=min(23,(bottom-80)/6);
        s.label("點選切換 · 無 / 熟練 / 專精",x,58,W,s.red);
        for(int i=0;i<18;i++){
            int k=i,m=b.mastery[i];
            int xx=x+(i%3)*c,y=76+i/3*dy;
            s.key(SK[i]+" "+new String[]{"○","●","◆"}[m],xx,y,c-2,m!=0,()->{
                if(b.base!=null){tell("保留底卡技能");return;}b.mastery[k]=(m+1)%3;
            });
        }
        if(bottom>240)s.paragraph("背景的固定技能會另行計入。此頁未限制可選數量，請與 DM 核對。",x,220,W,bottom);
    }
    boolean eligible(Row r){
        String k=r.kind();
        boolean ok=switch(step){
            case 3->more?k.equals("subrace"):k.equals("race");
            case 6->more?Set.of("optionalfeature","classFeature","subclassFeature","action","reward","language","psionic","charoption").contains(k):k.equals("feat");
            case 7->k.equals("classFeature")||k.equals("subclassFeature");
            case 8->k.equals("item")||k.equals("baseitem")||k.equals("itemMastery");
            default->k.equals(KEYS[step]);
        };
        if(!ok)return false;
        if(step==9&&ring>=0&&Catalog.num(r.json(),"level",-1)!=ring)return false;
        if(edition==1&&!Set.of("XPHB","XDMG","XMM").contains(r.book()))return false;
        if(edition==2&&!Set.of("PHB","DMG","MM").contains(r.book()))return false;
        var b=draft();
        return add||CharBuilder.fits(r,b.get("class"),b.get("subclass"),b.level);
    }
    void browse(int x,int y,int W,int bottom){
        var book=Bookshelf.book;var part=Ranges.PARTS[step==6&&more?7:PART[step]];
        int c=W/3;
        s.key(Bookshelf.busy?"載入中…":"下載"+part.label(),x,y,c-2,false,()->d.shelf.run(()->SourceBook.fetch(part)));
        s.key(new String[]{"全部來源","dnd2024","dnd5e"}[edition],x+c,y,c-2,false,()->edition=(edition+1)%3);
        if(step==9)s.key(ring<0?"全部環級":ring+" 環",x+2*c,y,c,false,()->ring=ring>=9?-1:ring+1);
        else if(step==6||step==3)s.key(step==6?(more?"其他特性":"專長"):(more?"亞種":"種族"),x+2*c,y,c,more,()->more=!more);
        else s.key("清除搜尋",x+2*c,y,c,false,()->d.field.setText(""));
        String term=d.field.getText(),query=step+"/"+edition+"/"+more+"/"+ring+"/"+term;
        if(book!=null&&(prev!=book||!last.equals(query))){
            prev=book;last=query;list=book.find("",term).stream().filter(this::eligible).sorted(Comparator.comparingInt(r->r.name().equalsIgnoreCase(term)?0:r.name().toLowerCase(Locale.ROOT).startsWith(term.toLowerCase(Locale.ROOT))?1:2)).toList();d.offset=0;
        }
        s.label(Bookshelf.busy?"正在背景讀取，請稍候":list.isEmpty()?"沒有符合項目，請載入分類或重設篩選":list.size()+" 筆 · 點選預覽"+(step==7?" · 依等級與職業篩選":""),x,y+22,W,s.red);
        int per=max(1,(bottom-y-54)/18),end=d.limit(per,list.size());
        for(int j=d.offset;j<end;j++){
            Row r=list.get(j);int yy=y+36+(j-d.offset)*18;
            boolean chosen=!add&&draft().choices.contains(r),hi=s.over(x,yy,W,17);
            s.fill(x,yy,W,17,hi||chosen?blood:j%2==0?s.panel:s.row1);
            s.label((chosen?"✓  ":"")+r.name()+r.suffix(),x+4,yy+4,W-63,hi||chosen?light:s.dark);
            s.center(r.book(),x+W-59,yy+4,55,hi||chosen?light:s.red);
            s.hit(x,yy,W,17,()->{row=r;desc=CharBuilder.detail(r);oldOff=d.offset;d.offset=0;});
        }
        if(list.size()>per)s.page(x,bottom-17,W,per,list.size());
    }
    void detail(int x,int y,int W,int bottom){
        var r=row;
        var b=draft();Action f;
        try{
            if(add){
                Actor a=d.a;
                int lev=a.level>0?a.level:1,mod=a.mod[a.casting>=0?a.casting:3];
                f=CharBuilder.action(r,mod,2+(lev-1)/4,lev);
            }else f=b.convert(r);
        }catch(RuntimeException error){tell("內容無法轉換");back();return;}
        s.label(r.label(),x,y+3,W,s.red);
        s.label(f.kind==5?"手動裁定  ·  "+r.source():d.actionInfo(f),x,y+17,W,s.dark);
        var font=mc().textRenderer;var lines=font.wrapLines(Text.literal(desc),W-8);
        s.paper(x,y+31,W,bottom-y-52);
        int per=max(1,(bottom-y-59)/12),end=d.limit(per,lines.size());
        for(int j=d.offset;j<end;j++)d.g.drawText(font,lines.get(j),x+4,y+35+(j-d.offset)*12,s.dark,false);
        if(lines.size()>per)s.page(x,bottom-18,W,per,lines.size());
        s.key("‹ 返回",12,d.height-24,65,false,this::back);
        boolean has=b.choices.contains(row);
        s.key(add?(view.gm||!view.requireApproval&&!view.order.contains(d.a.id)?"加入 "+d.a.title():"申請給 "+d.a.name):has?"移出角色卡":"加入角色卡",d.width-147,d.height-24,135,true,()->{
            if(add){
                if(!target.equals(Client.selected)){tell("選取已改變");return;}
                boolean ask=!view.gm&&(view.requireApproval||view.order.contains(d.a.id));
                d.emit(ask?"requestAction":"custom",-1,G.toJson(f),"",0,0);
                d.go(9);s.change(from);return;
            }
            try{b.toggle(r);b.prune();back();prev=null;tell((has?"移出 ":"已加入 ")+r.name());}
            catch(Exception err){tell("項目已滿，請先移除其他選項");}
        });
    }
    void review(int x,int W,int bottom){
        var b=draft();
        try{
            var a=b.build();
            s.label("HP "+a.max+"   AC "+a.ac+"   速度 "+a.speed*5+" 呎   DC "+(8+b.pb()+b.modifier()),x,59,W,s.red);
            s.label("環位 "+Arrays.toString(Arrays.copyOfRange(a.cap,1,10)),x,75,W,s.sub);
        }catch(RuntimeException ex){s.label("請先移除無效項目",x,59,W,s.red);}
        var rows=b.choices;
        int per=max(1,(bottom-106)/18),end=d.limit(per,rows.size());
        for(int i=d.offset;i<end;i++){
            Row r=rows.get(i);
            s.key("−  "+r.label(),x,89+(i-d.offset)*18,W,false,()->{rows.remove(r);b.prune();});
        }
        if(rows.size()>per)s.page(x,bottom-17,W,per,rows.size());
    }
    void preview(){
        try{
            Actor pc=draft().build();
            d.go(4);d.preview=new Catalog.Card(pc.name,"PC",G.toJson(pc),true,"MCVTT · 5etools","");
        }catch(Exception ex){tell("請先核對草稿內容");}
    }
}
