package star;

import java.nio.file.*;
import java.util.*;
import java.util.concurrent.Callable;
import net.minecraft.text.Text;
import org.lwjgl.util.tinyfd.TinyFileDialogs;
import static star.Client.*;
import static star.Desk.*;
import static star.Table.*;
import static star.SourceBook.*;
import static java.lang.Math.*;

final class Bookshelf {
    static SourceBook book;
    static boolean busy;
    static String status="";
    static Path cache(){return catalogFile().resolveSibling("sources-v1.gz");}
    final Desk d;
    CharBuilder draft=new CharBuilder();
    boolean active;
    int mode,edit,prior;
    String query="",filter="",last="",details="";
    Row row;Action action;
    SourceBook previous;List<Row> matches=List.of();
    Bookshelf(Desk screen){d=screen;}
    void open(int tab){
        d.go(4);active=true;switchTab(tab);
        if(book==null&&!busy)run(null);
    }
    void switchTab(int tab){
        mode=tab;edit=0;row=null;d.offset=0;d.confirm="";d.field.setText(tab==1?query:"");
    }
    void run(Callable<SourceBook> source){
        if(busy){tell("正在讀取，請稍候");return;}
        busy=true;
        status=source==null?"讀取本機快取…":"背景載入中，可先離開此頁…";
        SourceBook known=book;
        var dest=cache();var game=mc();
        Thread.ofPlatform().daemon().name("MCVTT-Source").start(()->{
            try{
                var prev=known==null?SourceBook.load(dest):known;
                var next=source==null?prev:prev.merge(source.call());
                int added=next.rows.size()-prev.rows.size();
                if(added>0)next.save(dest);
                game.execute(()->{
                    book=next;busy=false;
                    status=source==null?"已快取 "+next.rows.size()+" 筆":"新增 "+added+" · 重複 "+next.duplicates+" · 略過 "+next.skipped+" · 共 "+next.rows.size()+" 筆";
                    if(source!=null){System.out.println("MCVTT: "+status);tell(status);}
                });
            }catch(Exception|StackOverflowError ex){
                game.execute(()->{busy=false;
                    status=ex.getClass()==IllegalArgumentException.class?ex.getMessage():"讀取失敗 · 可改拖入發行 ZIP 或清除損毀快取";
                    System.err.println("MCVTT: source failure "+ex.getClass().getSimpleName());tell(status);});
            }
        });
    }
    void local(Path p){d.go(4);active=true;switchTab(0);run(()->SourceBook.read(p));}
    void select(){
        try{
            String path=TinyFileDialogs.tinyfd_openFileDialog("Plutonium ZIP / 5etools JSON",null,null,"ZIP / JSON",false);
            if(path!=null)local(Path.of(path));
        }catch(Exception|LinkageError ex){tell("請拖入 ZIP 或 JSON");}
    }
    void reset(){
        if(busy){tell("正在讀取");return;}
        if(!d.confirm.equals("wipe")){d.confirm="wipe";return;}
        try{
            Files.deleteIfExists(cache());book=new SourceBook();draft=new CharBuilder();previous=null;matches=List.of();
            d.confirm="";status="已清除 5etools 快取與本次草稿，已建角色保留";
        }catch(Exception ex){tell("無法刪除本機快取");}
    }
    void draw(){
        int w=(d.width-18)/4;
        String[] titles={"線上載入","搜尋書庫","角卡草稿 "+draft.choices.size(),"‹ 本機圖鑑"};
        for(int i=0;i<4;i++){
            int t=i;
            d.btn(titles[i],10+i*w,48,w-2,t==mode?sea:muted,t==mode,()->{if(t==3)d.go(4);else switchTab(t);});
        }
        if(row!=null){entry();return;}
        switch(mode){case 0->sources();case 1->browse();case 2->compose();}
    }
    void sources(){
        int width=d.width-20;
        d.label("Plutonium 2.20.7  ·  GitHub 分類下載  /  只選有權使用的內容",10,71,width,gold);
        d.label(status,10,85,width,busy?gold:sea);
        int columns=d.width<400?3:4,col=(width+2)/columns;
        int per=max(1,(d.bottom-138)/19)*columns;
        int n=Ranges.PARTS.length;
        d.offset=min(max(0,d.offset),max(0,n-per));
        for(int i=d.offset;i<min(n,d.offset+per);i++){
            int j=i-d.offset;
            var part=Ranges.PARTS[i];String size=part.length()>1048576?String.format(Locale.ROOT,"%.1f MiB",part.length()/1048576d):((part.length()+1023)/1024)+" KiB";
            d.btn(part.label()+"  "+size,10+j%columns*col,99+j/columns*19,col-2,busy?muted:ink,false,()->{d.confirm="";run(()->SourceBook.fetch(part));});
        }
        if(per<n)d.pager(10,d.bottom-38,width,per,n);
        else if(d.bottom>=225)d.label("完成後點「搜尋書庫」。快取留在本機，輸入關鍵字不會連網。",10,d.bottom-36,width,muted);
        int half=width/2;
        d.btn("本機 ZIP / JSON",10,d.bottom-18,half-2,this::select);
        d.btn(d.confirm.equals("wipe")?"再按清除快取與草稿":"清除書庫快取",10+half,d.bottom-18,half,rose,false,this::reset);
        search();
    }
    void search(){
        d.input("名稱、分類、來源，例如 Fireball XPHB","搜尋",()->{query=d.field.getText();switchTab(1);});
    }
    void browse(){
        search();
        int width=d.width-20;
        query=d.field.getText();
        if(book==null){d.label(status,10,85,width,muted);return;}
        String key=filter+"\n"+query;
        if(previous!=book||!last.equals(key)){
            last=key;previous=book;matches=book.find(filter,query).stream().filter(r->d.bestiary||!r.kind().equals("monster")).toList();d.offset=0;
        }
        String[] keys=d.bestiary?new String[]{"monster"}:new String[]{"","spell","class","subclass","race","background","feat","item"};
        int col=(width+2)/keys.length;
        for(int j=0;j<keys.length;j++){
            String k=keys[j];
            d.btn(k.isEmpty()?"全部":TYPES5.get(k),10+col*j,68,col-2,filter.equals(k)?gold:ink,k.equals(filter),()->filter=k);
        }
        if(matches.isEmpty()&&filter.equals("monster")&&book.rows.stream().noneMatch(r->r.kind().equals("monster")))d.btn(busy?"載入中…":"載入授權怪物資料 · MM / XMM",10,93,width,sea,true,()->run(()->SourceBook.fetch(Ranges.PARTS[6])));
        else if(matches.isEmpty())d.label(book.rows.isEmpty()?"請先點「線上載入」選取分類，或拖入 ZIP。":"沒有符合的項目，試試「全部」或改用原文名稱。",10,100,width,muted);
        int per=max(1,(d.bottom-108)/18),end=d.limit(per,matches.size());
        for(int i=d.offset;i<end;i++){
            Row r=matches.get(i);
            boolean chosen=draft.choices.contains(r);
            if(d.bestiary&&view.gm&&r.kind().equals("monster"))d.btn("領怪物卡",10+width-70,88+18*(i-d.offset),70,gold,true,()->{
                try{d.emit("template",0,G.toJson(CharBuilder.monster(r)),"",0,0);}
                catch(RuntimeException ex){tell("此怪物需手動校正");}
            });
            d.btn((chosen?"✓  ":"")+r.label(),10,88+18*(i-d.offset),d.bestiary?width-73:width,chosen?sea:r.kind().equals("monster")?blue:ink,chosen,()->show(r));
        }
        d.pager(10,d.bottom-17,width,per,matches.size());
    }
    void show(Row r){
        try{
            action=r.kind().equals("monster")?null:draft.convert(r);
            details=CharBuilder.detail(r);
            row=r;prior=d.offset;d.offset=0;
        }catch(RuntimeException ex){tell("此項格式不支援，未修改角卡");}
    }
    void back(){row=null;d.offset=prior;}
    void entry(){
        int width=d.width-20;
        d.label(row.label()+" · "+row.source(),10,72,width,gold);
        String result=action==null?"NPC · 核對基本攻擊與附效":action.kind==5?"敘事 · 由主持人裁定":d.actionInfo(action)+" · "+COSTS[action.cost]+" · "+action.slot+" 環";
        d.label(result,10,86,width,sea);
        if(action!=null)d.label("依草稿 Lv."+draft.level+" "+AB[draft.ability()]+" 推算 · 僅基礎效果，授予前請核對",10,100,width,muted);
        var font=mc().textRenderer;
        var lines=font.wrapLines(Text.literal(details),width-6);
        int per=max(1,(d.bottom-154)/12),end=d.limit(per,lines.size());
        for(int j=d.offset;j<end;j++)d.g.drawTextWithShadow(font,lines.get(j),12,115+(j-d.offset)*12,ink);
        if(lines.size()>per)d.pager(10,d.bottom-37,width,per,lines.size());
        int y=d.bottom-18,c=width/3;
        d.btn("‹ 返回",10,y,c-2,this::back);
        if(action==null){
            if(view.gm)d.btn("預覽 NPC",10+c,y,2*c,sea,true,()->{
                try{Actor a=CharBuilder.monster(row);d.preview=new Catalog.Card(a.name,"NPC",G.toJson(a),true,row.source(),"");d.offset=0;}
                catch(RuntimeException ex){tell("這筆怪物數值需手動校正");}
            });
        }else{
            boolean has=draft.choices.contains(row);
            d.btn(has?"移出草稿":"加入角卡草稿",10+c,y,c-2,has?rose:sea,true,()->{
                try{draft.toggle(row);tell((has?"移出 · ":"加入 · ")+row.name());back();}
                catch(RuntimeException ex){tell("草稿已滿，最多 64 項");}
            });
            if(d.a!=null&&view.can(d.a))d.btn((view.gm?"授予 ":"申請給 ")+d.a.name,10+c*2,y,c,gold,false,()->{
                d.preview=new Catalog.Card(action.name,"5etools",G.toJson(action),false,row.source(),"");d.offset=0;
            });
        }
        search();
    }
    void edit(int kind){
        edit=kind;d.field.setText(kind==1?draft.name:""+draft.level+(draft.base==null?" "+String.join(" ",Arrays.stream(draft.scores).mapToObj(String::valueOf).toList()):""));d.focusInput();
    }
    void compose(){
        int width=d.width-20,c=(width+2)/4;
        d.btn("改名",10,68,c-2,()->edit(1));
        d.btn("等級與屬性",10+c,68,c-2,()->edit(2));
        d.btn("施法 "+AB[draft.ability()],10+2*c,68,c-2,()->draft.casting=(draft.ability()+1)%6);
        d.btn(d.confirm.equals("resetPC")?"確認重設":"重設",10+3*c,68,c-2,rose,false,()->{
            if(!d.confirm.equals("resetPC")){d.confirm="resetPC";return;}draft=new CharBuilder();switchTab(2);
        });
        if(edit!=0)d.input(edit==1?"角色姓名":"等級 力 敏 體 智 感 魅","確定",()->{
            try{
                if(edit==1)draft.name=clean(d.field.getText(),24);else draft.configure(d.field.getText());
                edit=0;d.field.setText("");d.setFocused(null);
            }catch(RuntimeException e){tell(edit==1?"姓名需為 1–24 字":"輸入 1–20 等級，可接六個能力值，例如 5 10 14 14 16 12 8");}
        });else search();
        Actor a;
        try{a=draft.build();}
        catch(RuntimeException ex){d.label("資料不完整，請移除有問題的項目或重設。",10,94,width,rose);a=null;}
        if(a!=null){
            d.label(a.name+" · Lv."+draft.level+"  HP "+a.max+"  AC "+a.ac+"  速度 "+a.speed*5+" 呎  DC "+(8+draft.pb()+draft.modifier())+"  "+a.actions.size()+"/64",10,91,width,gold);
            d.label(draft.base==null?"力 敏 體 智 感 魅  "+Arrays.toString(draft.scores)+"    "+a.bio:"沿用底卡能力與資源 · "+a.bio,10,105,width,ink);
        }
        d.label(edit==2?"輸入等級及六項能力值（力敏體智感魅），底卡只填等級":edit==1?"請在下方輸入角色姓名":"點選可移除。預估未著甲 AC、平均 HP，請核對熟練及環位。",10,119,width,muted);
        int per=max(1,(d.bottom-171)/18),end=d.limit(per,draft.choices.size());
        for(int i=d.offset;i<end;i++){
            Row r=draft.choices.get(i);
            d.btn("−   "+r.label(),10,132+(i-d.offset)*18,width,ink,false,()->draft.choices.remove(r));
        }
        if(draft.choices.size()>per)d.pager(10,d.bottom-37,width,per,draft.choices.size());
        d.btn("＋ 搜尋項目",10,d.bottom-18,width/2-2,()->switchTab(1));
        Actor pc=a;
        if(pc!=null)d.btn("預覽與送審",10+width/2,d.bottom-18,width/2,sea,true,()->{
            if(edit!=0){tell("請先確認輸入");return;}
            d.preview=new Catalog.Card(pc.name,"PC",G.toJson(pc),true,"5etools 角卡草稿","");d.offset=0;d.field.setText("");
        });
    }
}
