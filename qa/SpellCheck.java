package star;

import java.util.*;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.widget.ButtonWidget;
import static star.Table.*;

/** No GPU or networking: inspect the live widgets in each state and click through the choices. */
public final class SpellCheck {
    private static final class Font extends TextRenderer {
        Font(){super(id->null,false);}
        @Override public int getWidth(String s){return s.codePoints().map(cp->cp<128?6:9).sum();}
        @Override public String trimToWidth(String s,int size){
            while(!s.isEmpty()&&getWidth(s)>size)s=s.substring(0,s.offsetByCodePoints(s.length(),-1));
            return s;
        }
    }
    private static int checks;
    private static void require(boolean b,String msg){
        if(!b)throw new AssertionError("spell controls: "+msg);
        checks++;
    }
    static void load(Screen s,int w,int h)throws Exception{
        var f=Arrays.stream(Screen.class.getDeclaredFields()).filter(field->field.getType()==TextRenderer.class).findFirst().orElseThrow();
        f.setAccessible(true);f.set(s,new Font());s.width=w;s.height=h;
        if(s instanceof SummonScreen sc)sc.init();else ((QuickActions)s).init();
        bounds(s);
    }
    static ButtonWidget get(Screen s,String label){
        return s.children().stream().map(ButtonWidget.class::cast).filter(b->b.getMessage().getString().startsWith(label))
            .findFirst().orElseThrow(()->new AssertionError("missing "+label));
    }
    static void bounds(Screen s){
        var all=s.children().stream().map(ButtonWidget.class::cast).toList();
        for(int i=0;i<all.size();i++){
            var a=all.get(i);int x=a.getX(),y=a.getY(),r=x+a.getWidth(),b=y+a.getHeight();
            if(x<0||y<0||r>s.width||b>s.height)throw new AssertionError("outside "+a.getMessage());
            for(int j=0;j<i;j++){
                var z=all.get(j);
                if(x<z.getX()+z.getWidth()&&y<z.getY()+z.getHeight()&&z.getX()<r&&z.getY()<b)
                    throw new AssertionError("overlap "+a.getMessage()+" / "+z.getMessage());
            }
        }
    }
    static void click(Screen s,String name){
        var b=get(s,name);
        double x=b.getX()+b.getWidth()/2.,y=b.getY()+b.getHeight()/2.;
        require(b.active&&b.isMouseOver(x,y),"button "+name);
        b.onClick(x,y);bounds(s);
    }
    public static void run()throws Exception{
        View old=Client.view;
        try{exercise(320,240);exercise(640,360);}
        finally{Client.view=old;}
        System.out.println("QA B / summon controls: "+checks+" assertions at two GUI sizes, visibility, spell cycling, shapes and slot choices passed");
    }
    static void exercise(int width,int height)throws Exception{
        var t=new Table();t.enableParty();
        var a=Adventure.blank("光羽","a");a.hp=a.max=24;
        t.add(a,0,0);t.playing.put("a",a.id);
        Client.view=t.view("a",false,Map.of("a","Alice"));
        var quick=new QuickActions(a);load(quick,width,height);
        require(get(quick,"長休").active&&get(quick,"召喚物").active,"PC entry");
        var page=new SummonScreen(quick,a,-1);load(page,width,height);
        require(get(page,"建立召喚法術").active,"empty state");
        var f=Catalog.act("Find Familiar",5,5,0,1,"1d4",0,1,-1);f.section="spell";
        var g=Catalog.act("召喚信使",5,5,0,1,"1d4",0,0,-1);g.section="spell";
        a.actions.add(f);a.actions.add(g);
        page.refresh();bounds(page);
        require(page.spell==1,"ready spell first");
        click(page,"召喚信使");require(!get(page,"召喚 靈狼").active,"missing slots");
        a.slots[1]=a.cap[1]=2;a.slots[2]=a.cap[2]=1;page.refresh();
        click(page,"1 環");click(page,"蝙蝠");
        require(page.form==3&&page.level==2&&get(page,"召喚 蝙蝠").active,"selected form and slot");
        var ally=Summons.template(3,a);ally.body=UUID.randomUUID().toString();t.add(ally,1,0);
        Client.view=t.view("a",false,Map.of("a","Alice"));
        page.refresh();bounds(page);
        for(var name:List.of("指揮夥伴","移動","領夥伴卡","收回"))require(get(page,name).active,name);
        var pet=new QuickActions(ally);load(pet,width,height);
        require(get(pet,"移動").active&&!get(pet,"長休").active,"companion controls");
        Client.view.order=List.of(ally.id);Client.view.turn=ally.id;
        page.refresh();bounds(page);require(!get(page,"收回").active,"no recall during combat");
    }
}
