package star;

import java.lang.reflect.Field;
import java.util.*;
import net.minecraft.client.font.TextHandler;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.widget.ButtonWidget;
import net.minecraft.text.*;
import net.minecraft.util.Language;
import org.lwjgl.glfw.GLFW;

/** Pre-launch check of the actual screen and widget callbacks. No graphics or
 * audio context yet, so substitute glyph widths and dispatch via onClick. */
public final class ManualCheck {
    private static final class Font extends TextRenderer {
        final TextHandler handler=new TextHandler((code,style)->code<128?6f:9f);
        int lines;
        Font(){super(id->null,false);}
        @Override public int getWidth(String text){return (int)handler.getWidth(text);}
        @Override public List<OrderedText> wrapLines(StringVisitable text,int width){
            String value=text.getString();
            check(!value.isBlank()&&!value.contains("{"),"Empty step or unresolved binding: "+value);
            var parts=handler.wrapLines(text,width,Style.EMPTY);
            for(var part:parts)check(handler.getWidth(part)<=width,"Step too wide: "+part.getString());
            lines+=parts.size();
            return Language.getInstance().reorder(parts);
        }
    }
    private final Font font=new Font();
    private final TutorialScreen screen;
    private final List<String> groups,articles;
    private int pages;
    private static void check(boolean ok,String message){if(!ok)throw new AssertionError("Manual: "+message);}
    private ManualCheck(Guide guide,int width,int height)throws ReflectiveOperationException{
        screen=new TutorialScreen(null,guide.pages);
        articles=guide.pages;
        groups=guide==Guide.DM?TutorialPages.DM_GROUPS:TutorialPages.PLAYER_GROUPS;
        check(articles.size()==groups.size()*TutorialPages.PER_GROUP,"incomplete group");
        Field renderer=Arrays.stream(Screen.class.getDeclaredFields()).filter(f->f.getType()==TextRenderer.class).findFirst().orElseThrow();
        renderer.setAccessible(true);renderer.set(screen,font);
        screen.width=width;screen.height=height;screen.init();
    }
    private Object field(String key)throws ReflectiveOperationException{
        Field f=TutorialScreen.class.getDeclaredField(key);f.setAccessible(true);return f.get(screen);
    }
    private static String label(ButtonWidget button){return button.getMessage().getString();}
    private ButtonWidget button(String name){
        return screen.children().stream().map(ButtonWidget.class::cast).filter(b->label(b).equals(name)).findFirst()
            .orElseThrow(()->new AssertionError("Manual button not found: "+name));
    }
    private void click(String name){
        ButtonWidget b=button(name);
        check(b.active&&b.visible,"inactive "+name);
        double x=b.getX()+b.getWidth()/2.,y=b.getY()+b.getHeight()/2.;
        check(b.isMouseOver(x,y),"miss at center "+name);
        b.onClick(x,y);
    }
    private void bounds(){
        var buttons=screen.children().stream().map(ButtonWidget.class::cast).toList();
        for(int i=0;i<buttons.size();i++){
            var a=buttons.get(i);
            int left=a.getX(),top=a.getY(),right=left+a.getWidth(),bottom=top+a.getHeight();
            check(left>=0&&top>=0&&right<=screen.width&&bottom<=screen.height,"off screen: "+label(a));
            check(font.getWidth(label(a))<=a.getWidth()-(a.getWidth()>180?54:4),"label clipped: "+label(a));
            if(a.active)check(a.isMouseOver((left+right)/2.,(top+bottom)/2.),"unreachable: "+label(a));
            for(int j=0;j<i;j++){
                var b=buttons.get(j);
                check(right<=b.getX()||bottom<=b.getY()||left>=b.getX()+b.getWidth()||top>=b.getY()+b.getHeight(),
                    "overlap: "+label(a)+" and "+label(b));
            }
        }
    }
    private void at(int article,int part)throws ReflectiveOperationException{
        check((int)field("topic")==article&&(int)field("part")==part,"expected chapter "+article+", part "+part);
        bounds();
    }
    private int walk()throws ReflectiveOperationException{
        for(int i=0;i<articles.size();i++){
            int group=i/TutorialPages.PER_GROUP;
            click(groups.get(group));at(-1,0);
            String[] item=articles.get(i).split("\n");
            check(item.length>=5,"at least four numbered steps required: "+item[0]);
            font.lines=0;click(item[0]);at(i,0);
            var sheets=(List<?>)field("sheets");
            int total=sheets.size(),lines=0;
            for(var sheet:sheets){
                int rows=((List<?>)sheet).size();
                check(rows>0&&59+rows*(font.fontHeight+5)<=(int)field("h")-30,"article overlaps navigation: "+item[0]);
                lines+=rows;
            }
            check(lines>0&&lines==font.lines,"step lost when paginating: "+item[0]);
            pages+=total;
            for(int p=1;p<total;p++){click("下一頁 ›");at(i,p);}
            for(int p=total-2;p>=0;p--){click("‹ 上一頁");at(i,p);}
            for(int p=1;p<total;p++){screen.keyPressed(GLFW.GLFW_KEY_PAGE_DOWN,0,0);at(i,p);}
            if(i+1<articles.size()){
                click("下一節 ›");at(i+1,0);
                click("‹ 上一節");at(i,total-1);
                click("回目錄");
            }else click("讀完了");
            at(-1,0);
            check((int)field("group")==group,"wrong group after returning to contents");
            click(item[0]);screen.close();at(-1,0);
            click(item[0]);screen.keyPressed(GLFW.GLFW_KEY_HOME,0,0);at(-1,0);
        }
        return pages;
    }
    public static void run()throws ReflectiveOperationException{
        int pages=0;
        for(var guide:List.of(Guide.PLAYER,Guide.DM)){
            pages+=new ManualCheck(guide,320,240).walk();
            pages+=new ManualCheck(guide,640,360).walk();
        }
        System.out.println("QA manuals: "+Guide.PLAYER.pages.size()+" player + "+Guide.DM.pages.size()+
            " DM chapters, "+pages+" pages at two GUI sizes, simulated glyph widths, widget/keyboard navigation passed");
    }
}
