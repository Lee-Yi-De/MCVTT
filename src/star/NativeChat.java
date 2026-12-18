package star;
import java.util.*;
import net.minecraft.text.Text;
import net.minecraft.client.gui.hud.ChatHudLine;
import static star.Client.*;
import static star.Table.*;

public final class NativeChat {
    static int mode=1,filter=-1;
    private static final Map<Text,Integer> marked=new WeakHashMap<>();
    static final int[] filters={-1,0,1,2};
    static void clear(){marked.clear();filter=-1;mode=1;}
    static void cycle(){
        mode=switch(mode){case 1->0;case 0->view.gm?4:-1;case 4->-1;default->1;};
    }
    static String speaker(){
        if(mode<0)return "原版";
        if(mode!=0)return CHANNEL[mode];
        var a=view.get(ChatRoute.actor(view,selected));
        return a==null?"場內 · 未選":"場內 "+a.name;
    }
    static void next(){
        filter=filter==2?-1:filter+1;
        mc().inGameHud.getChatHud().reset();
    }
    public static boolean hidden(ChatHudLine line){
        if(view==null||filter<0)return false;
        Integer c=marked.get(line.content());
        return c!=null&&!ChatRoute.visible(filter,c);
    }
    static void display(Entry entry){
        ReportScreen.incoming(entry);
        if(!prefs.chat&&entry.channel()==2)return;
        Text text=Text.literal("["+CHANNEL[entry.channel()]+"] "+entry.body()).withColor(Desk.colors[entry.channel()]);
        marked.put(text,entry.channel());
        mc().inGameHud.getChatHud().addMessage(text);
    }
    public static boolean route(String raw,boolean history){
        if(view==null||mc().player==null)return false;
        if(ZoneChat.route(raw))return true;
        var route=ChatRoute.parse(raw,mode,view.gm);
        if(route.channel()<0)return false;
        if(history)mc().inGameHud.getChatHud().addToMessageHistory(raw);
        if(route.channel()==2){FormulaScreen.sendRoll(route.body());return true;}
        String key=route.channel()==0?ChatRoute.actor(view,selected):"";
        if(route.channel()==0&&key.isEmpty()){tell("請先右鍵開啟自己的角色卡，或切換到場外");return true;}
        if(route.body().isBlank()||route.body().length()>240){tell("請輸入 1 至 240 字");return true;}
        send(G.toJson(new Cmd("chat",view.rev,key,0,0,route.channel(),0,route.body(),"")));
        if(!ChatRoute.visible(filter,route.channel()))tell("訊息已送出，目前的顯示篩選會隱藏它");
        return true;
    }
}
