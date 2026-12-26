package star;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.*;
import net.minecraft.client.gui.widget.*;
import net.minecraft.text.Text;
import static star.ZoneChat.*;
import static star.Client.*;

final class ZoneScreen extends Screen {
    final String draft;
    String name="",editing="",note="";
    TextFieldWidget field;
    boolean confirm;
    int page;
    final java.util.Map<Key,ButtonWidget> tabs=new java.util.HashMap<>();
    ButtonWidget next,report;
    ZoneScreen(String draft){super(Text.literal("RP 空間"));this.draft=draft;name=draftName;}
    public boolean shouldPause(){return false;}
    public void close(){mc().setScreen(new ChatScreen(draft));}
    void rebuild(){clearChildren();init();}
    ButtonWidget button(String label,int x,int y,int w,boolean enabled,Runnable run){
        var b=addDrawableChild(ButtonWidget.builder(Text.literal(label),k->run.run()).dimensions(width/2-148+x,height/2-110+y,w,18).build());
        b.active=enabled;
        return b;
    }
    void switchTo(String id,boolean ooc){select(id,ooc);close();}
    protected void init(){
        tabs.clear();
        int pages=Math.max(1,(list.zones().size()+3)/4);
        page=Math.min(page,pages-1);
        if(list.zones().stream().noneMatch(z->z.id().equals(editing))){editing="";confirm=false;}
        report=button(ReportScreen.unread>0?"戰報 •":"戰報",116,3,51,true,()->mc().setScreen(new ReportScreen(this)));
        button("一般聊天",170,3,69,true,()->switchTo("",false));
        button("返回",243,3,51,true,this::close);
        for(int i=0;i<4&&i+page*4<list.zones().size();i++){
            var z=list.zones().get(i+page*4);int y=29+i*22;
            boolean in=list.here().contains(z.id());
            tabs.put(new Key(z.id(),false),button(badge("場內",unread(z.id(),false)),154,y,44,in,()->switchTo(z.id(),false)));
            tabs.put(new Key(z.id(),true),button(badge("場外",unread(z.id(),true)),200,y,45,in,()->switchTo(z.id(),true)));
            button("管理",247,y,47,z.owner().equals(view.me),()->{editing=z.id();name=z.name();note="";confirm=false;rebuild();});
        }
        button("‹",2,118,23,page>0,()->{page--;rebuild();});
        button("›",71,118,23,page+1<pages,()->{page++;rebuild();});
        next=button("下一則未讀",99,118,120,nextUnread()!=null,()->{
            var target=nextUnread();if(target!=null)switchTo(target.zone(),target.ooc());
        });
        button("新空間",224,118,70,true,()->{editing="";name="";confirm=false;note="";rebuild();});
        field=new TextFieldWidget(textRenderer,width/2-144,height/2+53,136,17,Text.literal("RP 空間名稱"));
        field.setMaxLength(18);field.setPlaceholder(Text.literal("輸入 RP 空間名稱"));field.setText(name);
        field.setChangedListener(v->{name=v;confirm=false;});addDrawableChild(field);
        if(list.zones().isEmpty()||list.first()!=null){setFocused(field);field.setFocused(true);}
        if(editing.isEmpty()){
            button(list.first()==null?"標記第一角":"在此建立",146,162,79,true,()->{
                if(list.first()==null){draftName=name;request("mark","","");if(draft.isEmpty())mc().setScreen(null);else close();}
                else request("create","",name);
            });
            if(list.first()==null)button("單格建立",228,162,66,true,()->{
                if(name.isBlank()){note="請先輸入 RP 空間名稱";setFocused(field);field.setFocused(true);}
                else request("single","",name);
            });
            else button("取消框選",228,162,66,true,()->request("cancel","",""));
        }else{
            button("儲存名稱",146,162,79,true,()->request("rename",editing,name));
            button(confirm?"確定刪除":"刪除",228,162,66,true,()->{
                if(confirm)request("delete",editing,"");else{confirm=true;rebuild();}
            });
        }
    }
    public void tick(){
        if(view==null||mc().player==null){mc().setScreen(null);return;}
        // Update labels in place: rebuilding would discard text focus and cursor selection.
        tabs.forEach((key,button)->button.setMessage(Text.literal(badge(key.ooc()?"場外":"場內",unread(key)))));
        if(next!=null){next.active=nextUnread()!=null;next.setMessage(Text.literal(badge("下一則未讀",unreadTotal())));}
        if(report!=null)report.setMessage(Text.literal(ReportScreen.unread>0?"戰報 •":"戰報"));
    }
    public void renderBackground(DrawContext g,int x,int y,float dt){}
    public void render(DrawContext g,int mx,int my,float dt){
        if(view==null||mc().player==null)return;
        int x=width/2-148,y=height/2-110;
        g.fill(x-3,y-2,x+299,y+222,0xfb1b1c23);g.drawBorder(x-3,y-2,302,224,Desk.gold);
        g.fill(x-2,y-1,x+298,y+24,0xff57202b);
        g.drawTextWithShadow(textRenderer,textRenderer.trimToWidth("區塊 "+cell().x()+", "+cell().z(),108),x+4,y+8,Desk.gold);
        if(list.zones().isEmpty()){
            g.drawCenteredTextWithShadow(textRenderer,"這裡還沒有 RP 空間",x+148,y+50,Desk.gold);
            g.drawCenteredTextWithShadow(textRenderer,"輸入名稱，按「單格建立」即可使用。",x+148,y+72,Desk.muted);
            g.drawCenteredTextWithShadow(textRenderer,"想跨區塊？標記第一角，再走到對角。",x+148,y+88,Desk.muted);
        }
        for(int i=0;i<4&&i+page*4<list.zones().size();i++){
            var z=list.zones().get(i+page*4);int v=y+29+i*22;
            boolean in=list.here().contains(z.id());
            g.fill(x+2,v,x+152,v+18,z.id().equals(selectedZone)?0xff315249:0xff292c36);
            int missed=unread(z.id(),false)+unread(z.id(),true);
            String count=in?" · "+list.people(z.id()).size()+" 人"+(missed>0?" · 未讀 "+missed:""):"";
            g.drawTextWithShadow(textRenderer,textRenderer.trimToWidth((in?"":"區外 · ")+z.name()+count,145),x+5,v+5,in?Desk.ink:Desk.muted);
        }
        g.drawCenteredTextWithShadow(textRenderer,(page+1)+"/"+Math.max(1,(list.zones().size()+3)/4),x+48,y+123,Desk.gold);
        String status=editing.isEmpty()?list.first()==null?"建立 RP 空間  ·  一格為一個區塊":"第一角 "+list.first().x()+", "+list.first().z()+"  ·  目前所在區塊為第二角":"管理 RP 空間  ·  只有建立者可修改";
        g.drawTextWithShadow(textRenderer,status,x+4,y+145,Desk.gold);
        String hint=list.first()==null?"最多 32 × 32 區塊，重疊時可選台。":"選好對角後，輸入名稱，按「在此建立」。";
        g.drawTextWithShadow(textRenderer,textRenderer.trimToWidth(note.isEmpty()?hint:note,289),x+4,y+188,Desk.sea);
        g.drawTextWithShadow(textRenderer,"區內所有玩家可見 · 非私人頻道",x+4,y+203,Desk.muted);
        super.render(g,mx,my,dt);
        for(int i=0;i<4&&i+page*4<list.zones().size();i++){
            var z=list.zones().get(i+page*4);int v=y+29+i*22;
            if(mx>=x&&mx<x+152&&my>=v&&my<v+18){
                var tip=new java.util.ArrayList<Text>();
                tip.add(Text.literal(z.name()+" · "+z.by()));tip.add(Text.literal(z.dim()+" · "+z.dimensions()));
                tip.add(Text.literal("("+z.x()+", "+z.z()+") 至 ("+z.endX()+", "+z.endZ()+")"));
                tip.add(Text.literal("未讀 · 場內 "+unread(z.id(),false)+" / 場外 "+unread(z.id(),true)));
                var people=list.people(z.id());if(!people.isEmpty()){
                    tip.add(Text.literal("目前在場"));
                    for(String person:people.stream().limit(8).toList())tip.add(Text.literal("• "+person));
                    if(people.size()>8)tip.add(Text.literal("另有 "+(people.size()-8)+" 人"));
                }
                g.drawTooltip(textRenderer,tip,mx,my);
            }
        }
    }
}
